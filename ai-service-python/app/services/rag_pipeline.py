from __future__ import annotations

import time
import uuid
from typing import List

from app.core.config import settings
from app.schemas.models import PipelineStep, RagQueryRequest, RagQueryResponse
from app.services.intent_router import (
    build_conversational_reply,
    classify_intent,
    rewrite_with_history,
)
from app.services.llm_provider import generate_grounded_answer
from app.services.retriever import HybridRetriever
from app.storage.chunk_store import SqliteChunkStore, chunk_store as default_store


REFUSAL_MSG_NO_AUTH = (
    "### 合规访问拦截\n\n"
    "未在您当前部门及密级权限范围内的有效制度中检索到相关依据。\n\n"
    "- 若涉及跨部门或更高密级制度，请联系对应制度归属部门或风控管理员申请授权。"
)
REFUSAL_MSG_LOW_CONF = (
    "### 合规拒答（未检索到有效制度依据）\n\n"
    "在您当前权限范围内的制度知识库中，未找到与该问题直接相关的明确条款依据（最高检索置信度低于合规阈值）。\n\n"
    "- 为严格防范大模型幻觉与越权推测，系统已拒绝臆测作答；\n"
    "- 如您想了解当前权限可查询哪些制度，可直接输入 **“我能查哪些制度”**。"
)


class RagPipeline:
    def __init__(self, store: SqliteChunkStore = default_store) -> None:
        self.store = store
        self.retriever = HybridRetriever(store=store)

    def query(self, req: RagQueryRequest) -> RagQueryResponse:
        start = time.perf_counter()
        trace_id = req.trace_id or f"tr-{uuid.uuid4().hex[:16]}"
        steps: List[PipelineStep] = []

        # Step 1: 意图路由（区分寒暄/功能引导 vs 正式合规检索）
        t0 = time.perf_counter()
        intent = classify_intent(req.question)
        steps.append(
            PipelineStep(
                step="意图路由",
                status="ok",
                detail="寒暄/引导对话" if intent != "policy_qa" else "政企制度合规问答",
                duration_ms=int((time.perf_counter() - t0) * 1000),
            )
        )

        if intent in ("greeting", "capability_help"):
            t_auth = time.perf_counter()
            authorized_docs = self.store.query_authorized_chunks(
                role=req.auth_context.role,
                department=req.auth_context.department,
                clearance_level=req.auth_context.clearance_level,
            )
            doc_cnt = len({c["doc_code"] for c in authorized_docs})
            steps.append(
                PipelineStep(
                    step="RBAC 权限画像",
                    status="ok",
                    detail=f"授权有效制度 {doc_cnt} 份（{len(authorized_docs)} 条切片）",
                    duration_ms=int((time.perf_counter() - t_auth) * 1000),
                )
            )
            answer = build_conversational_reply(intent, req.auth_context, authorized_docs)
            latency = int((time.perf_counter() - start) * 1000)
            return RagQueryResponse(
                trace_id=trace_id,
                intent=intent,
                rewritten_query=None,
                answer=answer,
                refused=False,
                refusal_reason=None,
                retrieval_strategy=req.strategy,
                llm_provider="intent_router",
                latency_ms=latency,
                authorized_pool_size=len(authorized_docs),
                max_confidence=1.0,
                citations=[],
                pipeline_steps=steps,
            )

        # Step 2: 多轮上下文指代消解
        effective_query, rewritten_query = rewrite_with_history(req.question, req.history)
        if rewritten_query:
            steps.append(
                PipelineStep(
                    step="多轮指代消解",
                    status="ok",
                    detail=f"结合历史会话重构检索词",
                    duration_ms=0,
                )
            )

        # Step 3: Pre-Filtering RBAC + 混合检索与重排
        t_ret = time.perf_counter()
        citations, max_conf, pool_size = self.retriever.retrieve(
            question=effective_query,
            auth=req.auth_context,
            strategy=req.strategy,
            top_k=req.top_k,
        )
        ret_ms = int((time.perf_counter() - t_ret) * 1000)

        if pool_size == 0 or not citations:
            steps.append(
                PipelineStep(
                    step="Pre-Filtering 检索",
                    status="blocked",
                    detail="当前权限范围内无有效授权切片，触发合规拒答",
                    duration_ms=ret_ms,
                )
            )
            latency = int((time.perf_counter() - start) * 1000)
            return RagQueryResponse(
                trace_id=trace_id,
                intent="policy_qa",
                rewritten_query=rewritten_query,
                answer=REFUSAL_MSG_NO_AUTH,
                refused=True,
                refusal_reason="NO_AUTHORIZED_CHUNKS",
                retrieval_strategy=req.strategy,
                llm_provider="policy_guard",
                latency_ms=latency,
                authorized_pool_size=pool_size,
                max_confidence=0.0,
                citations=[],
                pipeline_steps=steps,
            )

        steps.append(
            PipelineStep(
                step="Pre-Filtering 混合检索",
                status="ok" if max_conf >= settings.REFUSAL_THRESHOLD else "blocked",
                detail=f"授权池 {pool_size} 条切片 → Top-1 置信度 {max_conf * 100:.1f}%（阈值 {settings.REFUSAL_THRESHOLD * 100:.0f}%）",
                duration_ms=ret_ms,
            )
        )

        # Step 4: 防幻觉合规拒答门控
        if max_conf < settings.REFUSAL_THRESHOLD:
            steps.append(
                PipelineStep(
                    step="防幻觉门控",
                    status="blocked",
                    detail="置信度低于阈值（可能为越权查询或制度库外问题），禁止模型臆测",
                    duration_ms=0,
                )
            )
            latency = int((time.perf_counter() - start) * 1000)
            return RagQueryResponse(
                trace_id=trace_id,
                intent="policy_qa",
                rewritten_query=rewritten_query,
                answer=REFUSAL_MSG_LOW_CONF,
                refused=True,
                refusal_reason=f"LOW_CONFIDENCE({max_conf:.2f}<{settings.REFUSAL_THRESHOLD:.2f})",
                retrieval_strategy=req.strategy,
                llm_provider="policy_guard",
                latency_ms=latency,
                authorized_pool_size=pool_size,
                max_confidence=round(max_conf, 4),
                citations=[],
                pipeline_steps=steps,
            )

        # Step 5: 过滤低噪引用并生成带溯源回答
        filtered_citations = [
            c for c in citations
            if c.score >= max(settings.REFUSAL_THRESHOLD * 0.85, max_conf * 0.45)
        ] or [citations[0]]

        t_gen = time.perf_counter()
        answer, provider_used = generate_grounded_answer(
            question=effective_query,
            citations=filtered_citations,
            force_extractive=req.force_extractive,
        )
        gen_ms = int((time.perf_counter() - t_gen) * 1000)
        steps.append(
            PipelineStep(
                step="原文溯源生成",
                status="ok",
                detail=f"通道 {provider_used} · 绑定 {len(filtered_citations)} 条原文引用",
                duration_ms=gen_ms,
            )
        )

        latency = int((time.perf_counter() - start) * 1000)
        return RagQueryResponse(
            trace_id=trace_id,
            intent="policy_qa",
            rewritten_query=rewritten_query,
            answer=answer,
            refused=False,
            refusal_reason=None,
            retrieval_strategy=req.strategy,
            llm_provider=provider_used,
            latency_ms=latency,
            authorized_pool_size=pool_size,
            max_confidence=round(max_conf, 4),
            citations=filtered_citations,
            pipeline_steps=steps,
        )


rag_pipeline = RagPipeline()
