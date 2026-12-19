from __future__ import annotations

import json
import sqlite3
import threading
from pathlib import Path
from typing import Dict, List, Optional

from app.core.config import settings


class SqliteChunkStore:
    """
    本地零 Docker 模式持久化切片与向量索引库（SQLite + NumPy）。
    所有检索前必须通过 query_authorized_chunks 执行刚性 Pre-Filtering SQL。
    """

    def __init__(self, db_path: Optional[str] = None) -> None:
        self.db_path = db_path or settings.SQLITE_DB_PATH
        Path(self.db_path).parent.mkdir(parents=True, exist_ok=True)
        self._lock = threading.RLock()
        self._init_schema()

    def _connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(self.db_path, check_same_thread=False)
        conn.row_factory = sqlite3.Row
        return conn

    def _init_schema(self) -> None:
        with self._lock, self._connect() as conn:
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS policy_chunk (
                    chunk_id        TEXT PRIMARY KEY,
                    doc_id          INTEGER NOT NULL,
                    doc_code        TEXT NOT NULL,
                    doc_title       TEXT NOT NULL,
                    department      TEXT NOT NULL,
                    security_level  INTEGER NOT NULL,
                    status          TEXT NOT NULL DEFAULT 'ACTIVE',
                    chapter         TEXT NOT NULL DEFAULT '',
                    article_no      TEXT NOT NULL DEFAULT '',
                    chunk_index     INTEGER NOT NULL DEFAULT 0,
                    content         TEXT NOT NULL,
                    tokens_json     TEXT NOT NULL,
                    embedding_json  TEXT NOT NULL
                )
                """
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_chunk_perm ON policy_chunk (status, security_level, department)"
            )
            conn.execute("CREATE INDEX IF NOT EXISTS idx_chunk_doc ON policy_chunk (doc_id)")
            conn.commit()

    def replace_document_chunks(self, doc_id: int, chunks: List[Dict]) -> int:
        with self._lock, self._connect() as conn:
            conn.execute("DELETE FROM policy_chunk WHERE doc_id = ?", (doc_id,))
            conn.executemany(
                """
                INSERT INTO policy_chunk (
                    chunk_id, doc_id, doc_code, doc_title, department,
                    security_level, status, chapter, article_no, chunk_index,
                    content, tokens_json, embedding_json
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                [
                    (
                        c["chunk_id"],
                        c["doc_id"],
                        c["doc_code"],
                        c["doc_title"],
                        c["department"],
                        c["security_level"],
                        c["status"],
                        c["chapter"],
                        c["article_no"],
                        c["chunk_index"],
                        c["content"],
                        json.dumps(c["tokens"], ensure_ascii=False),
                        json.dumps(c["embedding"]),
                    )
                    for c in chunks
                ],
            )
            conn.commit()
            return len(chunks)

    def update_document_status(self, doc_id: int, status: str) -> int:
        with self._lock, self._connect() as conn:
            cur = conn.execute(
                "UPDATE policy_chunk SET status = ? WHERE doc_id = ?",
                (status.upper(), doc_id),
            )
            conn.commit()
            return cur.rowcount

    def delete_document_chunks(self, doc_id: int) -> int:
        with self._lock, self._connect() as conn:
            cur = conn.execute("DELETE FROM policy_chunk WHERE doc_id = ?", (doc_id,))
            conn.commit()
            return cur.rowcount

    def list_document_chunks(self, doc_id: int) -> List[Dict]:
        with self._lock, self._connect() as conn:
            rows = conn.execute(
                """
                SELECT chunk_id, doc_id, doc_code, doc_title, department,
                       security_level, status, chapter, article_no, chunk_index, content
                FROM policy_chunk
                WHERE doc_id = ?
                ORDER BY chunk_index ASC
                """,
                (doc_id,),
            ).fetchall()
            return [dict(r) for r in rows]

    def query_authorized_chunks(self, role: str, department: str, clearance_level: int) -> List[Dict]:
        """
        核心安全红线（Pre-Filtering）：
        在检索执行前严格按文档状态、密级权限与部门归属过滤候选切片，绝不先召回后过滤。
        """
        role_u = role.upper()
        dept_u = department.upper()
        with self._lock, self._connect() as conn:
            rows = conn.execute(
                """
                SELECT chunk_id, doc_id, doc_code, doc_title, department,
                       security_level, status, chapter, article_no, chunk_index,
                       content, tokens_json, embedding_json
                FROM policy_chunk
                WHERE status = 'ACTIVE'
                  AND security_level <= ?
                  AND (? = 'ADMIN' OR department = 'ALL' OR department = ?)
                ORDER BY doc_id ASC, chunk_index ASC
                """,
                (int(clearance_level), role_u, dept_u),
            ).fetchall()
            result: List[Dict] = []
            for r in rows:
                d = dict(r)
                d["tokens"] = json.loads(d.pop("tokens_json"))
                d["embedding"] = json.loads(d.pop("embedding_json"))
                result.append(d)
            return result

    def count_chunks(self) -> int:
        with self._lock, self._connect() as conn:
            row = conn.execute("SELECT COUNT(1) AS cnt FROM policy_chunk").fetchone()
            return int(row["cnt"]) if row else 0


class PostgresChunkStore(SqliteChunkStore):
    """生产 PostgreSQL + pgvector 适配器（STORAGE_BACKEND=postgres 时启用）。"""

    def __init__(self) -> None:
        import psycopg2
        import psycopg2.extras

        self._psycopg2 = psycopg2
        self._extras = psycopg2.extras
        self._lock = threading.RLock()

    def _pg_connect(self):
        return self._psycopg2.connect(
            host=settings.POSTGRES_HOST,
            port=settings.POSTGRES_PORT,
            dbname=settings.POSTGRES_DB,
            user=settings.POSTGRES_USER,
            password=settings.POSTGRES_PASSWORD,
        )

    def replace_document_chunks(self, doc_id: int, chunks: List[Dict]) -> int:
        with self._lock, self._pg_connect() as conn, conn.cursor() as cur:
            cur.execute("DELETE FROM policy_chunk WHERE doc_id = %s", (doc_id,))
            for c in chunks:
                vec_str = "[" + ",".join(f"{x:.6f}" for x in c["embedding"]) + "]"
                cur.execute(
                    """
                    INSERT INTO policy_chunk (
                        chunk_id, doc_id, doc_code, doc_title, department,
                        security_level, status, chapter, article_no, chunk_index,
                        content, tokens_json, embedding
                    ) VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s::vector)
                    """,
                    (
                        c["chunk_id"],
                        c["doc_id"],
                        c["doc_code"],
                        c["doc_title"],
                        c["department"],
                        c["security_level"],
                        c["status"],
                        c["chapter"],
                        c["article_no"],
                        c["chunk_index"],
                        c["content"],
                        json.dumps(c["tokens"], ensure_ascii=False),
                        vec_str,
                    ),
                )
            conn.commit()
            return len(chunks)

    def update_document_status(self, doc_id: int, status: str) -> int:
        with self._lock, self._pg_connect() as conn, conn.cursor() as cur:
            cur.execute("UPDATE policy_chunk SET status = %s WHERE doc_id = %s", (status.upper(), doc_id))
            conn.commit()
            return cur.rowcount

    def delete_document_chunks(self, doc_id: int) -> int:
        with self._lock, self._pg_connect() as conn, conn.cursor() as cur:
            cur.execute("DELETE FROM policy_chunk WHERE doc_id = %s", (doc_id,))
            conn.commit()
            return cur.rowcount

    def list_document_chunks(self, doc_id: int) -> List[Dict]:
        with self._lock, self._pg_connect() as conn, conn.cursor(cursor_factory=self._extras.RealDictCursor) as cur:
            cur.execute(
                """
                SELECT chunk_id, doc_id, doc_code, doc_title, department,
                       security_level, status, chapter, article_no, chunk_index, content
                FROM policy_chunk WHERE doc_id = %s ORDER BY chunk_index ASC
                """,
                (doc_id,),
            )
            return [dict(r) for r in cur.fetchall()]

    def query_authorized_chunks(self, role: str, department: str, clearance_level: int) -> List[Dict]:
        role_u = role.upper()
        dept_u = department.upper()
        with self._lock, self._pg_connect() as conn, conn.cursor(cursor_factory=self._extras.RealDictCursor) as cur:
            cur.execute(
                """
                SELECT chunk_id, doc_id, doc_code, doc_title, department,
                       security_level, status, chapter, article_no, chunk_index,
                       content, tokens_json, embedding::text AS embedding_text
                FROM policy_chunk
                WHERE status = 'ACTIVE'
                  AND security_level <= %s
                  AND (%s = 'ADMIN' OR department = 'ALL' OR department = %s)
                ORDER BY doc_id ASC, chunk_index ASC
                """,
                (int(clearance_level), role_u, dept_u),
            )
            result: List[Dict] = []
            for r in cur.fetchall():
                d = dict(r)
                d["tokens"] = json.loads(d.pop("tokens_json"))
                vec_text = d.pop("embedding_text") or "[]"
                d["embedding"] = [float(x) for x in vec_text.strip("[]").split(",") if x]
                result.append(d)
            return result

    def count_chunks(self) -> int:
        with self._lock, self._pg_connect() as conn, conn.cursor() as cur:
            cur.execute("SELECT COUNT(1) FROM policy_chunk")
            row = cur.fetchone()
            return int(row[0]) if row else 0


def build_chunk_store(db_path: Optional[str] = None) -> SqliteChunkStore:
    if settings.STORAGE_BACKEND == "postgres" and db_path is None:
        return PostgresChunkStore()
    return SqliteChunkStore(db_path=db_path)


chunk_store = build_chunk_store()
