from __future__ import annotations

import time
import uuid

from app.core.config import settings
from app.schemas.models import RagQueryRequest, RagQueryResponse
from app.services.llm_provider import generate_grounded_answer
from app.services.retriever import HybridRetriever
from app.storage.chunk_store import SqliteChunkStore, chunk_store as default_store


REFUSAL_MSG_NO_AUTH = (
    "【合规拒答】未在您当前部门及密级权限范围内的有效制度中检索到相关依据。"
    "如确属工作需要，请联系对应制度归属部门或管理员申请查阅授权。"
)
REFUSAL_MSG_LOW_CONF = (
    "【合规拒答】当前权限范围内的制度知识库中未找到与该问题直接相关的明确条款依据（检索置信度低于合规阈值）。"
    "为防范大模型幻觉，系统已拒绝臆测作答，请尝试补充具体业务关键词或核对制度适用范围。"
)


class RagPipeline:
    def __init__(self, store: SqliteChunkStore = default_store) -> None:
        self.store = store
        self.retriever = HybridRetriever(store=store)

    def query(self, req: RagQueryRequest) -> RagQueryResponse:
        start = time.perf_counter()
        trace_id = req.trace_id or f"tr-{uuid.uuid4().hex[:16]}"

        citations, max_conf, pool_size = self.retriever.retrieve(
            question=req.question,
            auth=req.auth_context,
            strategy=req.strategy,
            top_k=req.top_k,
        )

        # 1. 无授权候选切片 -> 强制拒答
        if pool_size == 0 or not citations:
            latency = int((time.perf_counter() - start) * 1000)
            return RagQueryResponse(
                trace_id=trace_id,
                answer=REFUSAL_MSG_NO_AUTH,
                refused=True,
                refusal_reason="NO_AUTHORIZED_CHUNKS",
                retrieval_strategy=req.strategy,
                llm_provider="policy_guard",
                latency_ms=latency,
                citations=[],
            )

        # 2. 最高相关度低于合规拒答阈值 -> 强制拒答，绝不编造
        if max_conf < settings.REFUSAL_THRESHOLD:
            latency = int((time.perf_counter() - start) * 1000)
            return RagQueryResponse(
                trace_id=trace_id,
                answer=REFUSAL_MSG_LOW_CONF,
                refused=True,
                refusal_reason=f"LOW_CONFIDENCE({max_conf:.2f}<{settings.REFUSAL_THRESHOLD:.2f})",
                retrieval_strategy=req.strategy,
                llm_provider="policy_guard",
                latency_ms=latency,
                citations=[],
            )

        # 3. 过滤掉明显无关的尾部噪声引用，保留高相关溯源条款
        filtered_citations = [
            c for c in citations
            if c.score >= max(settings.REFUSAL_THRESHOLD * 0.85, max_conf * 0.45)
        ] or [citations[0]]

        answer, provider_used = generate_grounded_answer(
            question=req.question,
            citations=filtered_citations,
            force_extractive=req.force_extractive,
        )
        latency = int((time.perf_counter() - start) * 1000)
        return RagQueryResponse(
            trace_id=trace_id,
            answer=answer,
            refused=False,
            refusal_reason=None,
            retrieval_strategy=req.strategy,
            llm_provider=provider_used,
            latency_ms=latency,
            citations=filtered_citations,
        )


rag_pipeline = RagPipeline()
