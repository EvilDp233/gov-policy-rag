from __future__ import annotations

import json
import time
import uuid
from typing import Iterator, List

from app.core.config import settings
from app.schemas.models import AuthContext, PipelineStep, RagQueryRequest, RagQueryResponse
from app.services.intent_router import (
    build_conversational_reply,
    classify_intent,
    rewrite_with_history,
)
from app.services.llm_provider import (
    call_raw_llm_chat,
    generate_grounded_answer,
    get_thinking_profile,
    normalize_thinking_level,
    stream_grounded_answer,
    stream_raw_llm_chat,
)
from app.services.retriever import HybridRetriever
from app.storage.chunk_store import SqliteChunkStore, chunk_store as default_store


REFUSAL_MSG_NO_AUTH = (
    "### 合规访问拦截\n\n"
    "未在您当前部门及密级权限范围内的有效制度中检索到相关依据。\n\n"
    "- 若涉及跨部门或更高密级制度，请联系对应制度归属部门或风控管理员申请授权。"
)
REFUSAL_MSG_RBAC_BLOCK = (
    "### RBAC 越权访问拦截\n\n"
    "系统检测到该问题涉及您当前部门或密级权限范围之外的受限制度，已由安全网关强制拦截，禁止检索与模型作答。\n\n"
    "- 如确属业务需要，请联系对应制度归属部门或管理员申请查阅授权。"
)
REFUSAL_MSG_LOW_CONF = (
    "### 合规拒答（未检索到有效制度依据）\n\n"
    "当前处于 **严格制度合规模式**，在您权限范围内的制度知识库中未找到与该问题直接相关的明确条款依据（最高检索置信度低于合规阈值）。\n\n"
    "- 如需进行非制度类的通用办公对话（如写邮件、概念解释、公文润色），可在顶部切换至 **「制度优先 + 通用协作」** 模式；\n"
    "- 如您想了解当前权限可查哪些制度，可直接输入 **“我能查哪些制度”**。"
)


class RagPipeline:
    def __init__(self, store: SqliteChunkStore = default_store) -> None:
        self.store = store
        self.retriever = HybridRetriever(store=store)

    def _active_model_status_text(self, thinking_level: str) -> str:
        profile = get_thinking_profile(thinking_level)
        if settings.LLM_PROVIDER == "openai_compat" and settings.LLM_API_KEY:
            return f"已接入云端大模型通道（`openai_compat:{settings.LLM_MODEL}`，思考档位：{profile['label']}）"
        if settings.LLM_PROVIDER == "ollama":
            return f"已配置本地私有化 Ollama 通道（`ollama:{settings.OLLAMA_MODEL}`）"
        return "当前运行在离线原文溯源模式（未配置外部 API Key）"

    def _touches_restricted_policy(self, query: str, auth: AuthContext) -> bool:
        if auth.role.upper() == "ADMIN" and auth.clearance_level >= 3:
            return False
        admin_ctx = AuthContext(user_id=0, role="ADMIN", department="ALL", clearance_level=3)
        all_cits, max_all_conf, _ = self.retriever.retrieve(query, admin_ctx, "hybrid_rerank", top_k=3)
        if max_all_conf < settings.REFUSAL_THRESHOLD:
            return False
        for c in all_cits:
            if c.score >= settings.REFUSAL_THRESHOLD:
                unauthorized_level = c.security_level > auth.clearance_level
                unauthorized_dept = (auth.role.upper() != "ADMIN") and (c.department not in ("ALL", auth.department.upper()))
                if unauthorized_level or unauthorized_dept:
                    return True
        return False

    def query(self, req: RagQueryRequest) -> RagQueryResponse:
        start = time.perf_counter()
        trace_id = req.trace_id or f"tr-{uuid.uuid4().hex[:16]}"
        thinking_level = normalize_thinking_level(req.thinking_level)
        thinking_profile = get_thinking_profile(thinking_level)
        effective_top_k = max(req.top_k, int(thinking_profile["top_k"])) if thinking_level == "high" else req.top_k
        steps: List[PipelineStep] = []

        # Step 1: 意图路由
        t0 = time.perf_counter()
        intent = classify_intent(req.question)
        steps.append(
            PipelineStep(
                step="意图路由",
                status="ok",
                detail="寒暄/能力与状态咨询" if intent != "policy_qa" else f"合规问答 · {thinking_profile['label']}",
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
            seen_docs = {}
            for c in authorized_docs:
                if c["doc_code"] not in seen_docs:
                    seen_docs[c["doc_code"]] = f"《{c['doc_title']}》({c['doc_code']})"
            steps.append(
                PipelineStep(
                    step="RBAC 权限画像",
                    status="ok",
                    detail=f"授权有效制度 {len(seen_docs)} 份（{len(authorized_docs)} 条切片）",
                    duration_ms=int((time.perf_counter() - t_auth) * 1000),
                )
            )

            answer = None
            reasoning = None
            usage = None
            provider_used = "intent_router"
            if not req.force_extractive:
                sys_prompt = (
                    "你是政企制度合规智能问答助手 GovPolicyRAG。"
                    f"当前模型状态：{self._active_model_status_text(thinking_level)}。"
                    f"当前登录用户角色：{req.auth_context.role}，部门：{req.auth_context.department}，密级：{req.auth_context.clearance_level}。"
                    f"该用户当前有权查阅的制度清单：{', '.join(seen_docs.values()) if seen_docs else '暂无'}。"
                    "请用专业、友好、简洁的 Markdown 回答用户的寒暄、功能咨询或当前模型状态询问，"
                    "绝对不要提及或猜测清单之外的任何未授权制度，并可顺手推荐 2-3 个可直接提问的业务问题。"
                )
                hist_dicts = [{"role": h.role, "content": h.content} for h in req.history]
                t_llm = time.perf_counter()
                # 寒暄/状态咨询默认低开销直出（仅当用户显式开启高思考时才用高档）
                chat_lv = thinking_level if thinking_level in ("off", "low") else "off"
                llm_res = call_raw_llm_chat(sys_prompt, req.question, hist_dicts, thinking_level=chat_lv)
                if llm_res.answer:
                    answer = llm_res.answer
                    reasoning = llm_res.reasoning_content
                    usage = llm_res.usage
                    provider_used = llm_res.provider_used
                    tok_desc = f" · {usage.total_tokens} tok" if usage else ""
                    steps.append(
                        PipelineStep(
                            step="大模型自然交互",
                            status="ok",
                            detail=f"通道 {provider_used}{tok_desc}",
                            duration_ms=int((time.perf_counter() - t_llm) * 1000),
                        )
                    )

            if not answer:
                answer = build_conversational_reply(intent, req.auth_context, authorized_docs)
                answer += f"\n\n> 当前模型状态：{self._active_model_status_text(thinking_level)}"

            latency = int((time.perf_counter() - start) * 1000)
            return RagQueryResponse(
                trace_id=trace_id,
                intent=intent,
                rewritten_query=None,
                answer=answer,
                reasoning_content=reasoning,
                thinking_level=thinking_level,
                refused=False,
                refusal_reason=None,
                retrieval_strategy=req.strategy,
                llm_provider=provider_used,
                latency_ms=latency,
                authorized_pool_size=len(authorized_docs),
                max_confidence=1.0,
                usage=usage,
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
                    detail="结合历史会话重构检索词",
                    duration_ms=0,
                )
            )

        # Step 3: Pre-Filtering RBAC + 混合检索与重排
        t_ret = time.perf_counter()
        citations, max_conf, pool_size = self.retriever.retrieve(
            question=effective_query,
            auth=req.auth_context,
            strategy=req.strategy,
            top_k=effective_top_k,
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
                thinking_level=thinking_level,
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
                status="ok" if max_conf >= settings.REFUSAL_THRESHOLD else "warn",
                detail=f"授权池 {pool_size} 条切片 → Top-1 置信度 {max_conf * 100:.1f}%（阈值 {settings.REFUSAL_THRESHOLD * 100:.0f}%）",
                duration_ms=ret_ms,
            )
        )

        # Step 4: 低置信度门控
        if max_conf < settings.REFUSAL_THRESHOLD:
            if req.qa_mode == "general" and not req.force_extractive:
                if self._touches_restricted_policy(effective_query, req.auth_context):
                    steps.append(
                        PipelineStep(
                            step="越权碰撞拦截",
                            status="blocked",
                            detail="检测到触碰更高密级或跨部门受限制度，协作模式仍强制拦截",
                            duration_ms=0,
                        )
                    )
                    latency = int((time.perf_counter() - start) * 1000)
                    return RagQueryResponse(
                        trace_id=trace_id,
                        intent="policy_qa",
                        rewritten_query=rewritten_query,
                        answer=REFUSAL_MSG_RBAC_BLOCK,
                        thinking_level=thinking_level,
                        refused=True,
                        refusal_reason="RBAC_RESTRICTED_COLLISION",
                        retrieval_strategy=req.strategy,
                        llm_provider="policy_guard",
                        latency_ms=latency,
                        authorized_pool_size=pool_size,
                        max_confidence=round(max_conf, 4),
                        citations=[],
                        pipeline_steps=steps,
                    )

                t_gen = time.perf_counter()
                gen_sys = (
                    "你是政企办公智能助手 GovPolicyRAG（当前处于「制度优先 + 通用协作」模式）。"
                    "当前问题未命中企业规章制度条款。请先在开头用一句话声明“以下为通用办公参考建议，非本公司正式制度条款”，"
                    "然后专业、清晰地回答用户问题，严禁编造本公司内部制度条文。"
                )
                hist_dicts = [{"role": h.role, "content": h.content} for h in req.history]
                llm_res = call_raw_llm_chat(gen_sys, req.question, hist_dicts, thinking_level=thinking_level)
                if llm_res.answer:
                    tok_desc = f" · {llm_res.usage.total_tokens} tok" if llm_res.usage else ""
                    steps.append(
                        PipelineStep(
                            step="通用协作生成",
                            status="warn",
                            detail=f"{llm_res.provider_used} ({thinking_level}){tok_desc}",
                            duration_ms=int((time.perf_counter() - t_gen) * 1000),
                        )
                    )
                    latency = int((time.perf_counter() - start) * 1000)
                    return RagQueryResponse(
                        trace_id=trace_id,
                        intent="general_chat",
                        rewritten_query=rewritten_query,
                        answer=llm_res.answer,
                        reasoning_content=llm_res.reasoning_content,
                        thinking_level=thinking_level,
                        refused=False,
                        refusal_reason=None,
                        retrieval_strategy=req.strategy,
                        llm_provider=llm_res.provider_used,
                        latency_ms=latency,
                        authorized_pool_size=pool_size,
                        max_confidence=round(max_conf, 4),
                        usage=llm_res.usage,
                        citations=[],
                        pipeline_steps=steps,
                    )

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
                thinking_level=thinking_level,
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

        # Step 5: 过滤低噪引用并调用大模型按思考档位生成
        filtered_citations = [
            c for c in citations
            if c.score >= max(settings.REFUSAL_THRESHOLD * 0.85, max_conf * 0.45)
        ] or [citations[0]]

        t_gen = time.perf_counter()
        llm_res = generate_grounded_answer(
            question=effective_query,
            citations=filtered_citations,
            force_extractive=req.force_extractive,
            thinking_level=thinking_level,
        )
        gen_ms = int((time.perf_counter() - t_gen) * 1000)
        tok_desc = (
            f" · {llm_res.usage.total_tokens} tok (思考 {llm_res.usage.reasoning_tokens})"
            if llm_res.usage and llm_res.usage.total_tokens > 0
            else ""
        )
        steps.append(
            PipelineStep(
                step="原文溯源生成",
                status="ok",
                detail=f"{llm_res.provider_used} · {thinking_profile['label']}{tok_desc}",
                duration_ms=gen_ms,
            )
        )

        latency = int((time.perf_counter() - start) * 1000)
        return RagQueryResponse(
            trace_id=trace_id,
            intent="policy_qa",
            rewritten_query=rewritten_query,
            answer=llm_res.answer or "",
            reasoning_content=llm_res.reasoning_content,
            thinking_level=thinking_level,
            refused=False,
            refusal_reason=None,
            retrieval_strategy=req.strategy,
            llm_provider=llm_res.provider_used,
            latency_ms=latency,
            authorized_pool_size=pool_size,
            max_confidence=round(max_conf, 4),
            usage=llm_res.usage,
            citations=filtered_citations,
            pipeline_steps=steps,
        )

    def stream_query(self, req: RagQueryRequest) -> Iterator[str]:
        """
        全链路 SSE 流式生成器：
        先即时推送 meta（含授权检索结果、原文引用卡片与前置流水线），
        再实时流式推送 reasoning_delta（深度思考链）与 content_delta（正文逐字），
        最后推送完整 done 帧供 Java 网关原子持久化会话与审计日志。
        """
        def _sse(event_type: str, payload: dict) -> str:
            frame = {"type": event_type, **payload}
            return f"data: {json.dumps(frame, ensure_ascii=False)}\n\n"

        start = time.perf_counter()
        trace_id = req.trace_id or f"tr-{uuid.uuid4().hex[:16]}"
        thinking_level = normalize_thinking_level(req.thinking_level)
        thinking_profile = get_thinking_profile(thinking_level)
        effective_top_k = max(req.top_k, int(thinking_profile["top_k"])) if thinking_level == "high" else req.top_k
        steps: List[PipelineStep] = []

        t0 = time.perf_counter()
        intent = classify_intent(req.question)
        steps.append(
            PipelineStep(
                step="意图路由",
                status="ok",
                detail="寒暄/能力与状态咨询" if intent != "policy_qa" else f"合规问答 · {thinking_profile['label']}",
                duration_ms=int((time.perf_counter() - t0) * 1000),
            )
        )

        # 分支 A: 寒暄 / 能力与系统状态咨询
        if intent in ("greeting", "capability_help"):
            t_auth = time.perf_counter()
            authorized_docs = self.store.query_authorized_chunks(
                role=req.auth_context.role,
                department=req.auth_context.department,
                clearance_level=req.auth_context.clearance_level,
            )
            seen_docs = {}
            for c in authorized_docs:
                if c["doc_code"] not in seen_docs:
                    seen_docs[c["doc_code"]] = f"《{c['doc_title']}》({c['doc_code']})"
            steps.append(
                PipelineStep(
                    step="RBAC 权限画像",
                    status="ok",
                    detail=f"授权有效制度 {len(seen_docs)} 份（{len(authorized_docs)} 条切片）",
                    duration_ms=int((time.perf_counter() - t_auth) * 1000),
                )
            )
            yield _sse(
                "meta",
                {
                    "trace_id": trace_id,
                    "intent": intent,
                    "rewritten_query": None,
                    "thinking_level": thinking_level,
                    "retrieval_strategy": req.strategy,
                    "authorized_pool_size": len(authorized_docs),
                    "max_confidence": 1.0,
                    "citations": [],
                    "pipeline_steps": [s.model_dump() for s in steps],
                },
            )

            fallback_reply = (
                build_conversational_reply(intent, req.auth_context, authorized_docs)
                + f"\n\n> 当前模型状态：{self._active_model_status_text(thinking_level)}"
            )
            sys_prompt = (
                "你是政企制度合规智能问答助手 GovPolicyRAG。"
                f"当前模型状态：{self._active_model_status_text(thinking_level)}。"
                f"当前登录用户角色：{req.auth_context.role}，部门：{req.auth_context.department}，密级：{req.auth_context.clearance_level}。"
                f"该用户当前有权查阅的制度清单：{', '.join(seen_docs.values()) if seen_docs else '暂无'}。"
                "请用专业、友好、简洁的 Markdown 回答用户的寒暄、功能咨询或当前模型状态询问，"
                "绝对不要提及或猜测清单之外的任何未授权制度，并可顺手推荐 2-3 个可直接提问的业务问题。"
            )
            hist_dicts = [{"role": h.role, "content": h.content} for h in req.history]
            chat_lv = thinking_level if thinking_level in ("off", "low") else "off"
            t_llm = time.perf_counter()
            end_info = None
            for ev in stream_raw_llm_chat(sys_prompt, req.question, hist_dicts, thinking_level=chat_lv, fallback_text=fallback_reply):
                if ev["type"] in ("reasoning_delta", "content_delta"):
                    yield _sse(ev["type"], {"delta": ev["delta"]})
                elif ev["type"] == "stream_end":
                    end_info = ev

            answer = (end_info or {}).get("answer") or fallback_reply
            reasoning = (end_info or {}).get("reasoning_content")
            usage = (end_info or {}).get("usage")
            provider_used = (end_info or {}).get("provider_used") or "intent_router"
            if provider_used != "intent_router":
                tok_desc = f" · {usage.total_tokens} tok" if usage else ""
                steps.append(
                    PipelineStep(
                        step="大模型自然交互",
                        status="ok",
                        detail=f"通道 {provider_used}{tok_desc}",
                        duration_ms=int((time.perf_counter() - t_llm) * 1000),
                    )
                )
            final_resp = RagQueryResponse(
                trace_id=trace_id,
                intent=intent,
                rewritten_query=None,
                answer=answer,
                reasoning_content=reasoning,
                thinking_level=thinking_level,
                refused=False,
                refusal_reason=None,
                retrieval_strategy=req.strategy,
                llm_provider=provider_used,
                latency_ms=int((time.perf_counter() - start) * 1000),
                authorized_pool_size=len(authorized_docs),
                max_confidence=1.0,
                usage=usage,
                citations=[],
                pipeline_steps=steps,
            )
            yield _sse("done", {"response": final_resp.model_dump()})
            return

        # 分支 B: 正式合规检索与多轮消解
        effective_query, rewritten_query = rewrite_with_history(req.question, req.history)
        if rewritten_query:
            steps.append(PipelineStep(step="多轮指代消解", status="ok", detail="结合历史会话重构检索词", duration_ms=0))

        t_ret = time.perf_counter()
        citations, max_conf, pool_size = self.retriever.retrieve(
            question=effective_query,
            auth=req.auth_context,
            strategy=req.strategy,
            top_k=effective_top_k,
        )
        ret_ms = int((time.perf_counter() - t_ret) * 1000)

        if pool_size == 0 or not citations:
            steps.append(PipelineStep(step="Pre-Filtering 检索", status="blocked", detail="当前权限范围内无有效授权切片，触发合规拒答", duration_ms=ret_ms))
            final_resp = RagQueryResponse(
                trace_id=trace_id, intent="policy_qa", rewritten_query=rewritten_query, answer=REFUSAL_MSG_NO_AUTH,
                thinking_level=thinking_level, refused=True, refusal_reason="NO_AUTHORIZED_CHUNKS",
                retrieval_strategy=req.strategy, llm_provider="policy_guard",
                latency_ms=int((time.perf_counter() - start) * 1000), authorized_pool_size=pool_size,
                max_confidence=0.0, citations=[], pipeline_steps=steps,
            )
            yield _sse("meta", {"trace_id": trace_id, "intent": "policy_qa", "rewritten_query": rewritten_query, "thinking_level": thinking_level, "retrieval_strategy": req.strategy, "authorized_pool_size": pool_size, "max_confidence": 0.0, "citations": [], "pipeline_steps": [s.model_dump() for s in steps]})
            yield _sse("content_delta", {"delta": REFUSAL_MSG_NO_AUTH})
            yield _sse("done", {"response": final_resp.model_dump()})
            return

        steps.append(
            PipelineStep(
                step="Pre-Filtering 混合检索",
                status="ok" if max_conf >= settings.REFUSAL_THRESHOLD else "warn",
                detail=f"授权池 {pool_size} 条切片 → Top-1 置信度 {max_conf * 100:.1f}%（阈值 {settings.REFUSAL_THRESHOLD * 100:.0f}%）",
                duration_ms=ret_ms,
            )
        )

        # 低置信度门控
        if max_conf < settings.REFUSAL_THRESHOLD:
            if req.qa_mode == "general" and not req.force_extractive:
                if self._touches_restricted_policy(effective_query, req.auth_context):
                    steps.append(PipelineStep(step="越权碰撞拦截", status="blocked", detail="检测到触碰更高密级或跨部门受限制度，协作模式仍强制拦截", duration_ms=0))
                    final_resp = RagQueryResponse(
                        trace_id=trace_id, intent="policy_qa", rewritten_query=rewritten_query, answer=REFUSAL_MSG_RBAC_BLOCK,
                        thinking_level=thinking_level, refused=True, refusal_reason="RBAC_RESTRICTED_COLLISION",
                        retrieval_strategy=req.strategy, llm_provider="policy_guard",
                        latency_ms=int((time.perf_counter() - start) * 1000), authorized_pool_size=pool_size,
                        max_confidence=round(max_conf, 4), citations=[], pipeline_steps=steps,
                    )
                    yield _sse("meta", {"trace_id": trace_id, "intent": "policy_qa", "rewritten_query": rewritten_query, "thinking_level": thinking_level, "retrieval_strategy": req.strategy, "authorized_pool_size": pool_size, "max_confidence": round(max_conf, 4), "citations": [], "pipeline_steps": [s.model_dump() for s in steps]})
                    yield _sse("content_delta", {"delta": REFUSAL_MSG_RBAC_BLOCK})
                    yield _sse("done", {"response": final_resp.model_dump()})
                    return

                yield _sse("meta", {"trace_id": trace_id, "intent": "general_chat", "rewritten_query": rewritten_query, "thinking_level": thinking_level, "retrieval_strategy": req.strategy, "authorized_pool_size": pool_size, "max_confidence": round(max_conf, 4), "citations": [], "pipeline_steps": [s.model_dump() for s in steps]})
                gen_sys = (
                    "你是政企办公智能助手 GovPolicyRAG（当前处于「制度优先 + 通用协作」模式）。"
                    "当前问题未命中企业规章制度条款。请先在开头用一句话声明“以下为通用办公参考建议，非本公司正式制度条款”，"
                    "然后专业、清晰地回答用户问题，严禁编造本公司内部制度条文。"
                )
                hist_dicts = [{"role": h.role, "content": h.content} for h in req.history]
                t_gen = time.perf_counter()
                end_info = None
                for ev in stream_raw_llm_chat(gen_sys, req.question, hist_dicts, thinking_level=thinking_level):
                    if ev["type"] in ("reasoning_delta", "content_delta"):
                        yield _sse(ev["type"], {"delta": ev["delta"]})
                    elif ev["type"] == "stream_end":
                        end_info = ev
                if end_info and end_info.get("answer"):
                    usage = end_info.get("usage")
                    tok_desc = f" · {usage.total_tokens} tok" if usage else ""
                    steps.append(PipelineStep(step="通用协作生成", status="warn", detail=f"{end_info['provider_used']} ({thinking_level}){tok_desc}", duration_ms=int((time.perf_counter() - t_gen) * 1000)))
                    final_resp = RagQueryResponse(
                        trace_id=trace_id, intent="general_chat", rewritten_query=rewritten_query,
                        answer=end_info["answer"], reasoning_content=end_info.get("reasoning_content"),
                        thinking_level=thinking_level, refused=False, refusal_reason=None,
                        retrieval_strategy=req.strategy, llm_provider=end_info["provider_used"],
                        latency_ms=int((time.perf_counter() - start) * 1000), authorized_pool_size=pool_size,
                        max_confidence=round(max_conf, 4), usage=usage, citations=[], pipeline_steps=steps,
                    )
                    yield _sse("done", {"response": final_resp.model_dump()})
                    return

            steps.append(PipelineStep(step="防幻觉门控", status="blocked", detail="置信度低于阈值（可能为越权查询或制度库外问题），禁止模型臆测", duration_ms=0))
            final_resp = RagQueryResponse(
                trace_id=trace_id, intent="policy_qa", rewritten_query=rewritten_query, answer=REFUSAL_MSG_LOW_CONF,
                thinking_level=thinking_level, refused=True, refusal_reason=f"LOW_CONFIDENCE({max_conf:.2f}<{settings.REFUSAL_THRESHOLD:.2f})",
                retrieval_strategy=req.strategy, llm_provider="policy_guard",
                latency_ms=int((time.perf_counter() - start) * 1000), authorized_pool_size=pool_size,
                max_confidence=round(max_conf, 4), citations=[], pipeline_steps=steps,
            )
            yield _sse("meta", {"trace_id": trace_id, "intent": "policy_qa", "rewritten_query": rewritten_query, "thinking_level": thinking_level, "retrieval_strategy": req.strategy, "authorized_pool_size": pool_size, "max_confidence": round(max_conf, 4), "citations": [], "pipeline_steps": [s.model_dump() for s in steps]})
            yield _sse("content_delta", {"delta": REFUSAL_MSG_LOW_CONF})
            yield _sse("done", {"response": final_resp.model_dump()})
            return

        # 命中有效条款：先即时下发原文引用与前置流水线，再双流式输出思考链 + 正文
        filtered_citations = [
            c for c in citations
            if c.score >= max(settings.REFUSAL_THRESHOLD * 0.85, max_conf * 0.45)
        ] or [citations[0]]

        yield _sse(
            "meta",
            {
                "trace_id": trace_id,
                "intent": "policy_qa",
                "rewritten_query": rewritten_query,
                "thinking_level": thinking_level,
                "retrieval_strategy": req.strategy,
                "authorized_pool_size": pool_size,
                "max_confidence": round(max_conf, 4),
                "citations": [c.model_dump() for c in filtered_citations],
                "pipeline_steps": [s.model_dump() for s in steps],
            },
        )

        t_gen = time.perf_counter()
        end_info = None
        for ev in stream_grounded_answer(effective_query, filtered_citations, force_extractive=req.force_extractive, thinking_level=thinking_level):
            if ev["type"] in ("reasoning_delta", "content_delta"):
                yield _sse(ev["type"], {"delta": ev["delta"]})
            elif ev["type"] == "stream_end":
                end_info = ev

        gen_ms = int((time.perf_counter() - t_gen) * 1000)
        usage = (end_info or {}).get("usage")
        provider_used = (end_info or {}).get("provider_used") or "local_extractive"
        tok_desc = (
            f" · {usage.total_tokens} tok (思考 {usage.reasoning_tokens})"
            if usage and usage.total_tokens > 0
            else ""
        )
        steps.append(
            PipelineStep(
                step="原文溯源生成",
                status="ok",
                detail=f"{provider_used} · {thinking_profile['label']}{tok_desc}",
                duration_ms=gen_ms,
            )
        )
        final_resp = RagQueryResponse(
            trace_id=trace_id,
            intent="policy_qa",
            rewritten_query=rewritten_query,
            answer=(end_info or {}).get("answer") or "",
            reasoning_content=(end_info or {}).get("reasoning_content"),
            thinking_level=thinking_level,
            refused=False,
            refusal_reason=None,
            retrieval_strategy=req.strategy,
            llm_provider=provider_used,
            latency_ms=int((time.perf_counter() - start) * 1000),
            authorized_pool_size=pool_size,
            max_confidence=round(max_conf, 4),
            usage=usage,
            citations=filtered_citations,
            pipeline_steps=steps,
        )
        yield _sse("done", {"response": final_resp.model_dump()})


rag_pipeline = RagPipeline()
