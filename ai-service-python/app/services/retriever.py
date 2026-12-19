from __future__ import annotations

import math
import re
from typing import Dict, List, Tuple

import numpy as np
from rank_bm25 import BM25Okapi

from app.schemas.models import AuthContext, CitationItem
from app.services.chunker import tokenize_text
from app.services.embedder import embedder
from app.storage.chunk_store import SqliteChunkStore, chunk_store as default_store

_ARTICLE_QUERY_RE = re.compile(r"第[一二三四五六七八九十百千0-9]+条")


def _cosine_similarities(query_vec: List[float], doc_vecs: List[List[float]]) -> np.ndarray:
    q = np.asarray(query_vec, dtype=np.float32)
    mat = np.asarray(doc_vecs, dtype=np.float32)
    if mat.size == 0:
        return np.zeros((0,), dtype=np.float32)
    q_norm = float(np.linalg.norm(q))
    if q_norm <= 1e-8:
        return np.zeros((mat.shape[0],), dtype=np.float32)
    q = q / q_norm
    norms = np.linalg.norm(mat, axis=1, keepdims=True)
    norms = np.where(norms > 1e-8, norms, 1.0)
    mat_norm = mat / norms
    return np.clip(mat_norm @ q, 0.0, 1.0)


def _rank_positions(scores: List[float]) -> List[int]:
    """将降序分值映射为 1-based 排名。"""
    order = sorted(range(len(scores)), key=lambda i: scores[i], reverse=True)
    ranks = [len(scores)] * len(scores)
    for rank, idx in enumerate(order, start=1):
        ranks[idx] = rank
    return ranks


def _token_overlap_ratio(q_tokens: List[str], c_tokens: List[str]) -> float:
    q_set = set(q_tokens)
    if not q_set:
        return 0.0
    c_set = set(c_tokens)
    return len(q_set & c_set) / float(len(q_set))


class HybridRetriever:
    """
    支持 Pre-Filtering 权限前置隔离的多策略检索引擎：
    - vector_only: 纯语义向量余弦检索
    - bm25_only: 纯 BM25 词法检索
    - hybrid_rerank: BM25 + 向量 RRF 融合 + 条款/标题/覆盖率轻量特征重排
    """

    def __init__(self, store: SqliteChunkStore = default_store) -> None:
        self.store = store

    def retrieve(
        self,
        question: str,
        auth: AuthContext,
        strategy: str = "hybrid_rerank",
        top_k: int = 5,
    ) -> Tuple[List[CitationItem], float, int]:
        """
        返回: (citations, max_confidence, authorized_pool_size)
        """
        candidates = self.store.query_authorized_chunks(
            role=auth.role,
            department=auth.department,
            clearance_level=auth.clearance_level,
        )
        if not candidates:
            return [], 0.0, 0

        q_tokens = tokenize_text(question)
        q_vec = embedder.embed(question)
        explicit_articles = set(_ARTICLE_QUERY_RE.findall(question))

        # 1. 稠密语义相似度
        vec_scores = _cosine_similarities(q_vec, [c["embedding"] for c in candidates]).tolist()

        # 2. BM25 稀疏词法分值
        corpus_tokens = [c["tokens"] if c["tokens"] else ["_empty_"] for c in candidates]
        bm25 = BM25Okapi(corpus_tokens)
        raw_bm25 = [max(0.0, float(s)) for s in bm25.get_scores(q_tokens)] if q_tokens else [0.0] * len(candidates)
        max_bm25 = max(raw_bm25) if raw_bm25 else 0.0

        # 将 BM25 映射到可解释的 [0, 1] 置信度（避免单靠 corpus 相对最大值导致无匹配也拿高分）
        bm25_conf = [
            (1.0 - math.exp(-s / 4.5)) if s > 0 else 0.0
            for s in raw_bm25
        ]
        overlaps = [_token_overlap_ratio(q_tokens, c["tokens"]) for c in candidates]

        # 3. 按策略计算排序分与置信度
        scored: List[Tuple[int, float, float]] = []  # (idx, rank_score, confidence)

        if strategy == "vector_only":
            for i in range(len(candidates)):
                # 纯向量策略：按余弦相似度排序，并用语义相似度映射拒答置信度
                conf = min(0.99, max(0.0, vec_scores[i] * 1.15))
                scored.append((i, vec_scores[i], conf))
        elif strategy == "bm25_only":
            for i in range(len(candidates)):
                norm_bm25 = (raw_bm25[i] / max_bm25) if max_bm25 > 0 else 0.0
                conf = min(0.99, max(0.0, bm25_conf[i] * 0.72 + overlaps[i] * 0.38))
                scored.append((i, raw_bm25[i] + norm_bm25 * 0.01, conf))
        else:
            # hybrid_rerank: RRF 倒数排名融合 + 政企条款特征重排
            bm25_ranks = _rank_positions(raw_bm25)
            vec_ranks = _rank_positions(vec_scores)
            k_rrf = 60.0
            for i, c in enumerate(candidates):
                rrf = (0.55 / (k_rrf + bm25_ranks[i])) + (0.45 / (k_rrf + vec_ranks[i]))
                # 特征重排加成：显式条款号命中、制度标题命中、查询词高覆盖
                feature_boost = 0.0
                if explicit_articles and c["article_no"] in explicit_articles:
                    feature_boost += 0.012
                title_overlap = _token_overlap_ratio(q_tokens, tokenize_text(c["doc_title"] + " " + c["chapter"]))
                feature_boost += title_overlap * 0.004
                feature_boost += overlaps[i] * 0.008
                feature_boost += vec_scores[i] * 0.005

                rank_score = rrf + feature_boost

                # 综合可解释置信度（双路印证时高置信，双路皆弱时低置信触发拒答）
                raw_signal = 0.45 * bm25_conf[i] + 0.35 * vec_scores[i] + 0.35 * overlaps[i]
                if explicit_articles and c["article_no"] in explicit_articles:
                    raw_signal += 0.15
                if raw_bm25[i] <= 0.0 and vec_scores[i] < 0.25:
                    raw_signal *= 0.4
                conf = round(min(0.99, max(0.0, raw_signal)), 4)
                scored.append((i, rank_score, conf))

        scored.sort(key=lambda item: (item[1], item[2]), reverse=True)
        top_items = scored[:top_k]

        citations: List[CitationItem] = []
        for idx, _, conf in top_items:
            c = candidates[idx]
            snippet = c["content"]
            if len(snippet) > 260:
                snippet = snippet[:257] + "..."
            citations.append(
                CitationItem(
                    chunk_id=c["chunk_id"],
                    doc_id=c["doc_id"],
                    doc_code=c["doc_code"],
                    doc_title=c["doc_title"],
                    department=c["department"],
                    security_level=c["security_level"],
                    chapter=c["chapter"],
                    article_no=c["article_no"],
                    snippet=snippet,
                    score=round(float(conf), 4),
                )
            )

        max_conf = citations[0].score if citations else 0.0
        return citations, max_conf, len(candidates)
