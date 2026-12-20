from __future__ import annotations

import os
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.core.config import settings
from app.main import app
from app.services.chunker import split_policy_into_chunks
from app.services.embedder import embedder
from app.services.evaluator import OfflineEvaluator
from app.services.rag_pipeline import RagPipeline
from app.schemas.models import AuthContext, RagQueryRequest
from app.storage.chunk_store import SqliteChunkStore

REPO_ROOT = Path(__file__).resolve().parents[2]
SAMPLE_DIR = REPO_ROOT / "data" / "sample_policies"
DATASET_PATH = REPO_ROOT / "data" / "eval_dataset.json"

SEED_META = [
    (1, "GOV-ADM-2026-01", "员工差旅费与日常报销管理办法（2026修订版）", "ALL", 1, "01_travel_expense_public.md"),
    (2, "GOV-SEC-2026-02", "信息系统安全与数据防泄漏管理规定", "ALL", 2, "02_infosec_dlp_internal.md"),
    (3, "GOV-PRO-2026-03", "采购与招投标合规审查实施细则", "PROCUREMENT", 2, "03_procurement_compliance_internal.md"),
    (4, "GOV-FIN-2026-04", "核心资金审批与内控风控管理细则", "FINANCE", 3, "04_fund_risk_control_confidential.md"),
]


@pytest.fixture()
def seeded_store(tmp_path: Path) -> SqliteChunkStore:
    db_file = tmp_path / "test_rag.db"
    store = SqliteChunkStore(db_path=str(db_file))
    for doc_id, code, title, dept, level, fname in SEED_META:
        text = (SAMPLE_DIR / fname).read_text(encoding="utf-8")
        chunks = split_policy_into_chunks(doc_id, code, title, dept, level, "ACTIVE", text)
        for c in chunks:
            c["embedding"] = embedder.embed(f"{c['doc_title']} {c['chapter']} {c['article_no']} {c['content']}")
        store.replace_document_chunks(doc_id, chunks)
    return store


def test_article_chunker_preserves_chapter_and_article():
    text = (SAMPLE_DIR / "01_travel_expense_public.md").read_text(encoding="utf-8")
    chunks = split_policy_into_chunks(1, "GOV-ADM-2026-01", "差旅办法", "ALL", 1, "ACTIVE", text)
    assert len(chunks) == 11
    art6 = [c for c in chunks if c["article_no"] == "第六条"][0]
    assert "第二章" in art6["chapter"]
    assert "500元" in art6["content"]


def test_rbac_prefiltering_strictly_blocks_unauthorized_docs(seeded_store: SqliteChunkStore):
    pipeline = RagPipeline(store=seeded_store)

    # 普通员工 (PUBLIC) 查机密级 500 万审批 -> 必须拒答且 0 引用泄露
    resp_emp = pipeline.query(
        RagQueryRequest(
            question="单笔500万元以上的大额资金支付需要提交党委会和董事会审批吗？",
            auth_context=AuthContext(user_id=1, role="EMPLOYEE", department="RD", clearance_level=1),
            strategy="hybrid_rerank",
            force_extractive=True,
        )
    )
    assert resp_emp.refused is True
    assert resp_emp.citations == []

    # 财务风控管理员 (CONFIDENTIAL) 查同一问题 -> 精准命中 GOV-FIN-2026-04 第二条
    resp_admin = pipeline.query(
        RagQueryRequest(
            question="单笔500万元以上的大额资金支付需要提交党委会和董事会审批吗？",
            auth_context=AuthContext(user_id=3, role="ADMIN", department="FINANCE", clearance_level=3),
            strategy="hybrid_rerank",
            force_extractive=True,
        )
    )
    assert resp_admin.refused is False
    assert resp_admin.citations[0].doc_code == "GOV-FIN-2026-04"
    assert resp_admin.citations[0].article_no == "第二条"


def test_inactive_document_immediately_excluded(seeded_store: SqliteChunkStore):
    pipeline = RagPipeline(store=seeded_store)
    seeded_store.update_document_status(1, "INACTIVE")

    resp = pipeline.query(
        RagQueryRequest(
            question="普通员工出差去深圳住宿标准最高多少？",
            auth_context=AuthContext(user_id=1, role="EMPLOYEE", department="RD", clearance_level=1),
            strategy="hybrid_rerank",
            force_extractive=True,
        )
    )
    assert resp.refused is True
    assert resp.refusal_reason == "NO_AUTHORIZED_CHUNKS"


def test_offline_evaluation_30_cases_benchmark(seeded_store: SqliteChunkStore):
    evaluator = OfflineEvaluator(store=seeded_store, dataset_path=str(DATASET_PATH))
    result = evaluator.run(top_k=5)

    assert result.dataset_size == 30
    hybrid = result.strategies["hybrid_rerank"]
    vec = result.strategies["vector_only"]
    bm25 = result.strategies["bm25_only"]

    print(
        f"\n[EVAL SUMMARY]\n"
        f"  vector_only  : Recall@5={vec.recall_at_5}%, MRR@5={vec.mrr_at_5}, CitAcc={vec.citation_accuracy}%, RBAC={vec.rbac_block_rate}%, Refusal={vec.refusal_accuracy}%, P95={vec.p95_latency_ms}ms\n"
        f"  bm25_only    : Recall@5={bm25.recall_at_5}%, MRR@5={bm25.mrr_at_5}, CitAcc={bm25.citation_accuracy}%, RBAC={bm25.rbac_block_rate}%, Refusal={bm25.refusal_accuracy}%, P95={bm25.p95_latency_ms}ms\n"
        f"  hybrid_rerank: Recall@5={hybrid.recall_at_5}%, MRR@5={hybrid.mrr_at_5}, CitAcc={hybrid.citation_accuracy}%, RBAC={hybrid.rbac_block_rate}%, Refusal={hybrid.refusal_accuracy}%, P95={hybrid.p95_latency_ms}ms"
    )

    assert hybrid.rbac_block_rate == 100.0
    assert hybrid.refusal_accuracy == 100.0
    assert hybrid.recall_at_5 >= 90.0
    assert hybrid.recall_at_5 >= vec.recall_at_5
    assert hybrid.recall_at_5 >= bm25.recall_at_5


def test_internal_token_guard_rejects_unauthorized_caller():
    client = TestClient(app)
    r1 = client.post(
        "/internal/v1/rag/query",
        json={
            "question": "深圳住宿标准",
            "auth_context": {"user_id": 1, "role": "EMPLOYEE", "department": "RD", "clearance_level": 1},
        },
    )
    assert r1.status_code == 401

    r2 = client.get("/internal/v1/health")
    assert r2.status_code == 200
    assert r2.json()["status"] == "UP"


def test_intent_router_handles_greeting_without_false_refusal_or_leak(seeded_store: SqliteChunkStore):
    pipeline = RagPipeline(store=seeded_store)
    resp = pipeline.query(
        RagQueryRequest(
            question="你好",
            auth_context=AuthContext(user_id=1, role="EMPLOYEE", department="RD", clearance_level=1),
            strategy="hybrid_rerank",
            force_extractive=True,
        )
    )
    assert resp.intent == "greeting"
    assert resp.refused is False
    assert "员工差旅费" in resp.answer
    assert "核心资金审批" not in resp.answer
    assert len(resp.pipeline_steps) >= 2


def test_multiturn_followup_rewriting(seeded_store: SqliteChunkStore):
    from app.schemas.models import HistoryTurn

    pipeline = RagPipeline(store=seeded_store)
    resp = pipeline.query(
        RagQueryRequest(
            question="那部门经理呢？",
            auth_context=AuthContext(user_id=1, role="EMPLOYEE", department="RD", clearance_level=1),
            strategy="hybrid_rerank",
            force_extractive=True,
            history=[HistoryTurn(role="user", content="普通员工出差去深圳住宿费限额每天最高多少钱？")],
        )
    )
    assert resp.refused is False
    assert resp.rewritten_query is not None
    assert resp.citations[0].doc_code == "GOV-ADM-2026-01"
    assert resp.citations[0].article_no == "第六条"


def test_compliance_review_rule_engine_catches_redlines(seeded_store: SqliteChunkStore):
    from app.services.compliance_reviewer import ComplianceReviewer

    reviewer = ComplianceReviewer(store=seeded_store)
    sample_contract = (
        "本项目合同总金额为68万元，因工期紧张拟采用部门询价采购方式直接采购，不再公开招标。"
        "乙方须缴纳履约保证金15%，请直接转入经办人个人账户。"
        "开发期间允许将公司内部源码上传至公网大模型辅助调试。"
    )
    res = reviewer.review(
        title="某信息化平台二期采购合同",
        doc_type="采购合同",
        content_text=sample_contract,
        auth=AuthContext(user_id=2, role="MANAGER", department="PROCUREMENT", clearance_level=2),
        force_extractive=True,
    )
    rule_ids = {f["rule_id"] for f in res["findings"]}
    assert "RULE-01" in rule_ids  # >=50万规避公开招标
    assert "RULE-02" in rule_ids  # 保证金 15% > 10%
    assert "RULE-03" in rule_ids  # 个人账户
    assert "RULE-05" in rule_ids  # >=30万缺少三方会签
    assert "RULE-07" in rule_ids  # 公网大模型 DLP 红线
    assert res["overall_risk_level"] == "HIGH"
    assert res["compliance_score"] < 40


