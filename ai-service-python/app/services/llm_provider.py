from __future__ import annotations

import json
import logging
import os
import time
import urllib.request
from abc import ABC, abstractmethod
from dataclasses import dataclass
from typing import Dict, Iterator, List, Optional, Tuple

import httpx

from app.core.config import settings
from app.schemas.models import CitationItem, TokenUsage

logger = logging.getLogger(__name__)

# 四档思考深度与额度消耗配置（对应不同推理预算、输出上限与检索上下文宽度）
THINKING_PROFILES: Dict[str, Dict] = {
    "off": {
        "label": "关闭思考（极速省流）",
        "thinking_enabled": False,
        "reasoning_effort": None,
        "max_tokens": 900,
        "top_k": 3,
        "depth_hint": "请直接给出简明、准确的制度结论与条款引用，保持回复精炼。",
    },
    "low": {
        "label": "低思考（轻量推理）",
        "thinking_enabled": True,
        "reasoning_effort": "low",
        "max_tokens": 1400,
        "top_k": 4,
        "depth_hint": "请快速核对核心条款中的金额、时限或比例条件后给出清晰结论。",
    },
    "medium": {
        "label": "中思考（均衡推荐）",
        "thinking_enabled": True,
        "reasoning_effort": "medium",
        "max_tokens": 2600,
        "top_k": 5,
        "depth_hint": "请先系统梳理适用条件、例外情况和审批链路，再输出结构化合规解答。",
    },
    "high": {
        "label": "高思考（深度交叉核验）",
        "thinking_enabled": True,
        "reasoning_effort": "high",
        "max_tokens": 4096,
        "top_k": 8,
        "depth_hint": "请执行深度多条款交叉核验：逐一排查金额/职级/部门边界条件、前置审批与违规红线，并给出严谨的分步合规建议。",
    },
}


@dataclass
class LlmCallResult:
    answer: Optional[str]
    provider_used: str
    reasoning_content: Optional[str] = None
    usage: Optional[TokenUsage] = None


SYSTEM_PROMPT = (
    "你是政企制度合规智能问答助手（GovPolicyRAG）。"
    "请严格遵守以下合规红线：\n"
    "1. 只能依据下面提供的【已授权制度原文片段】作答，绝对禁止编造、推测或补充原文未提及的金额、比例、期限或审批流程。\n"
    "2. 回答开头或关键结论处必须明确标明引用来源，格式为《制度名称》第X条。\n"
    "3. 使用结构化 Markdown 输出（### 核心结论 + 分点依据 + 合规提醒），重点数字、金额、比例和红线要求必须用 **加粗** 突出。\n"
    "4. 如果提供的原文片段不足以回答该问题，请直接明确说明“当前权限范围内的有效制度中未检索到明确依据”。"
)


def normalize_thinking_level(level: Optional[str]) -> str:
    lv = (level or settings.DEFAULT_THINKING_LEVEL or "medium").strip().lower()
    return lv if lv in THINKING_PROFILES else "medium"


def get_thinking_profile(level: Optional[str]) -> Dict:
    return THINKING_PROFILES[normalize_thinking_level(level)]


def _resolve_proxy_url() -> Optional[str]:
    raw = os.getenv("HTTPS_PROXY") or os.getenv("https_proxy") or os.getenv("HTTP_PROXY") or os.getenv("http_proxy")
    if not raw:
        sys_proxies = urllib.request.getproxies()
        raw = sys_proxies.get("https") or sys_proxies.get("http")
    if not raw:
        return None
    raw = raw.strip()
    if raw.startswith("https://127.0.0.1:") or raw.startswith("https://localhost:"):
        return "http://" + raw[len("https://"):]
    return raw


def _build_cloud_httpx_client(timeout: float) -> httpx.Client:
    proxy_url = _resolve_proxy_url()
    if proxy_url:
        return httpx.Client(timeout=timeout, proxy=proxy_url, trust_env=False)
    return httpx.Client(timeout=timeout, trust_env=False)


def _parse_usage(data: Dict, thinking_enabled: bool) -> TokenUsage:
    u = data.get("usage") or {}
    prompt_t = int(u.get("prompt_tokens") or 0)
    comp_t = int(u.get("completion_tokens") or 0)
    total_t = int(u.get("total_tokens") or (prompt_t + comp_t))
    comp_details = u.get("completion_tokens_details") or {}
    reasoning_t = int(comp_details.get("reasoning_tokens") or 0)
    # 按 DeepSeek 公开计费量级估算人民币费用（输入 ~¥2/百万 tokens，思考/输出 ~¥8/百万 或常规 ~¥3/百万）
    out_price_per_m = 8.0 if (thinking_enabled or reasoning_t > 0) else 3.0
    cost_cny = (prompt_t * 2.0 + comp_t * out_price_per_m) / 1_000_000.0
    return TokenUsage(
        prompt_tokens=prompt_t,
        completion_tokens=comp_t,
        reasoning_tokens=reasoning_t,
        total_tokens=total_t,
        estimated_cost_cny=round(cost_cny, 6),
    )


def _post_openai_compat(messages: List[Dict[str, str]], thinking_level: str, default_temp: float = 0.1) -> Tuple[str, Optional[str], TokenUsage, str]:
    profile = get_thinking_profile(thinking_level)
    thinking_enabled = bool(profile["thinking_enabled"])
    url = f"{settings.LLM_BASE_URL.rstrip('/')}/chat/completions"
    headers = {
        "Authorization": f"Bearer {settings.LLM_API_KEY}",
        "Content-Type": "application/json",
    }

    payload: Dict = {
        "model": settings.LLM_MODEL,
        "max_tokens": profile["max_tokens"],
        "messages": messages,
    }

    is_reasoner_model = "reasoner" in settings.LLM_MODEL.lower() or "r1" in settings.LLM_MODEL.lower()
    if thinking_enabled:
        payload["thinking"] = {"type": "enabled"}
        if profile["reasoning_effort"]:
            payload["reasoning_effort"] = profile["reasoning_effort"]
    else:
        if not is_reasoner_model:
            payload["thinking"] = {"type": "disabled"}
            payload["temperature"] = default_temp

    timeout_sec = max(settings.LLM_TIMEOUT_SEC, 55.0 if thinking_level == "high" else 35.0)
    with _build_cloud_httpx_client(timeout_sec) as client:
        resp = client.post(url, headers=headers, json=payload)
        # 若非 DeepSeek 的第三方 OpenAI 兼容网关不支持 thinking / reasoning_effort 字段，自动剥离兼容重试
        if resp.status_code in (400, 422) and ("thinking" in payload or "reasoning_effort" in payload):
            retry_payload = {
                "model": settings.LLM_MODEL,
                "max_tokens": profile["max_tokens"],
                "messages": messages,
            }
            if not is_reasoner_model:
                retry_payload["temperature"] = default_temp
            resp = client.post(url, headers=headers, json=retry_payload)

        resp.raise_for_status()
        data = resp.json()
        msg = data["choices"][0]["message"]
        content = (msg.get("content") or "").strip()
        reasoning = (msg.get("reasoning_content") or "").strip() or None
        usage = _parse_usage(data, thinking_enabled)
        return content, reasoning, usage, f"openai_compat:{settings.LLM_MODEL}"


def _build_user_prompt(question: str, citations: List[CitationItem], thinking_level: str) -> str:
    profile = get_thinking_profile(thinking_level)
    max_cits = min(len(citations), profile["top_k"])
    ctx_blocks = []
    for idx, c in enumerate(citations[:max_cits], start=1):
        ctx_blocks.append(
            f"[引用{idx}] 《{c.doc_title}》({c.doc_code}) | {c.chapter} | {c.article_no} | 相关度:{c.score:.2f}\n"
            f"原文：{c.snippet}"
        )
    context_text = "\n\n".join(ctx_blocks)
    return (
        f"【已授权制度原文片段】\n{context_text}\n\n"
        f"【用户提问】\n{question}\n\n"
        f"【推理深度要求（{profile['label']}）】\n{profile['depth_hint']}"
    )


class BaseLLMProvider(ABC):
    name: str = "base"

    @abstractmethod
    def generate(self, question: str, citations: List[CitationItem], thinking_level: str) -> LlmCallResult:
        raise NotImplementedError


class LocalExtractiveProvider(BaseLLMProvider):
    name = "local_extractive"

    def generate(self, question: str, citations: List[CitationItem], thinking_level: str = "medium") -> LlmCallResult:
        if not citations:
            return LlmCallResult(
                answer="未在您当前权限范围内的有效制度中检索到相关依据，请确认问题范围或联系对应业务部门核实。",
                provider_used="local_extractive",
            )

        primary = citations[0]
        sec_label = "机密" if primary.security_level == 3 else ("内部" if primary.security_level == 2 else "公开")

        lines = [
            "### 核心合规依据",
            f"根据 **《{primary.doc_title}》{primary.article_no}**（`{primary.doc_code}` · {primary.chapter} · {sec_label}级）：",
            "",
            f"> {primary.snippet}",
        ]

        supplements = [
            c for c in citations[1:3]
            if c.score >= max(0.38, primary.score * 0.70)
        ]
        if supplements:
            lines.append("")
            lines.append("### 关联补充条款")
            for s in supplements:
                lines.append(
                    f"- **《{s.doc_title}》{s.article_no}**（{s.chapter}，置信度 `{s.score * 100:.0f}%`）："
                    f"{s.snippet[:130]}{'…' if len(s.snippet) > 130 else ''}"
                )

        lines.extend(
            [
                "",
                "---",
                "*提示：以上内容严格锚定已授权制度原文生成（离线防幻觉模式），可点击右侧溯源卡片打开完整制度全文并高亮定位该条。*",
            ]
        )
        return LlmCallResult(answer="\n".join(lines), provider_used="local_extractive")


class OpenAICompatProvider(BaseLLMProvider):
    name = "openai_compat"

    def generate(self, question: str, citations: List[CitationItem], thinking_level: str = "medium") -> LlmCallResult:
        messages = [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": _build_user_prompt(question, citations, thinking_level)},
        ]
        content, reasoning, usage, provider = _post_openai_compat(messages, thinking_level, default_temp=0.1)
        return LlmCallResult(answer=content, provider_used=provider, reasoning_content=reasoning, usage=usage)


class OllamaProvider(BaseLLMProvider):
    name = "ollama"

    def generate(self, question: str, citations: List[CitationItem], thinking_level: str = "medium") -> LlmCallResult:
        url = f"{settings.OLLAMA_BASE_URL.rstrip('/')}/api/chat"
        payload = {
            "model": settings.OLLAMA_MODEL,
            "stream": False,
            "options": {"temperature": 0.1},
            "messages": [
                {"role": "system", "content": SYSTEM_PROMPT},
                {"role": "user", "content": _build_user_prompt(question, citations, thinking_level)},
            ],
        }
        with httpx.Client(timeout=settings.LLM_TIMEOUT_SEC, trust_env=False) as client:
            resp = client.post(url, json=payload)
            resp.raise_for_status()
            data = resp.json()
            text = data["message"]["content"].strip()
            p_tok = int(data.get("prompt_eval_count") or 0)
            c_tok = int(data.get("eval_count") or 0)
            return LlmCallResult(
                answer=text,
                provider_used=f"ollama:{settings.OLLAMA_MODEL}",
                usage=TokenUsage(prompt_tokens=p_tok, completion_tokens=c_tok, total_tokens=p_tok + c_tok, estimated_cost_cny=0.0),
            )


_local_provider = LocalExtractiveProvider()
_openai_provider = OpenAICompatProvider()
_ollama_provider = OllamaProvider()


def generate_grounded_answer(
    question: str,
    citations: List[CitationItem],
    force_extractive: bool = False,
    thinking_level: Optional[str] = None,
) -> LlmCallResult:
    lv = normalize_thinking_level(thinking_level)
    if force_extractive or settings.LLM_PROVIDER == "local_extractive":
        return _local_provider.generate(question, citations, lv)

    if settings.LLM_PROVIDER == "openai_compat":
        if not settings.LLM_API_KEY:
            return _local_provider.generate(question, citations, lv)
        try:
            return _openai_provider.generate(question, citations, lv)
        except Exception as exc:
            logger.warning("OpenAI-compat call failed, falling back to local_extractive: %s", exc)
            fb = _local_provider.generate(question, citations, lv)
            fb.provider_used = "local_extractive(fallback)"
            return fb

    if settings.LLM_PROVIDER == "ollama":
        try:
            return _ollama_provider.generate(question, citations, lv)
        except Exception as exc:
            logger.warning("Ollama call failed, falling back to local_extractive: %s", exc)
            fb = _local_provider.generate(question, citations, lv)
            fb.provider_used = "local_extractive(fallback)"
            return fb

    return _local_provider.generate(question, citations, lv)


def call_raw_llm_chat(
    system_prompt: str,
    user_prompt: str,
    history: Optional[List[Dict[str, str]]] = None,
    thinking_level: Optional[str] = None,
) -> LlmCallResult:
    lv = normalize_thinking_level(thinking_level)
    messages: List[Dict[str, str]] = [{"role": "system", "content": system_prompt}]
    if history:
        messages.extend(history[-6:])
    messages.append({"role": "user", "content": user_prompt})

    if settings.LLM_PROVIDER == "openai_compat" and settings.LLM_API_KEY:
        try:
            content, reasoning, usage, provider = _post_openai_compat(messages, lv, default_temp=0.3)
            return LlmCallResult(answer=content, provider_used=provider, reasoning_content=reasoning, usage=usage)
        except Exception as exc:
            logger.warning("Direct cloud LLM chat failed: %s", exc)
            return LlmCallResult(answer=None, provider_used="local_extractive(fallback)")

    if settings.LLM_PROVIDER == "ollama":
        try:
            url = f"{settings.OLLAMA_BASE_URL.rstrip('/')}/api/chat"
            payload = {"model": settings.OLLAMA_MODEL, "stream": False, "options": {"temperature": 0.3}, "messages": messages}
            with httpx.Client(timeout=settings.LLM_TIMEOUT_SEC, trust_env=False) as client:
                resp = client.post(url, json=payload)
                resp.raise_for_status()
                data = resp.json()
                text = data["message"]["content"].strip()
                return LlmCallResult(answer=text, provider_used=f"ollama:{settings.OLLAMA_MODEL}")
        except Exception as exc:
            logger.warning("Direct Ollama chat failed: %s", exc)
            return LlmCallResult(answer=None, provider_used="local_extractive(fallback)")

    return LlmCallResult(answer=None, provider_used="local_extractive")


def _extract_http_error(exc: httpx.HTTPStatusError) -> str:
    try:
        err_json = exc.response.json()
        if isinstance(err_json, dict):
            err = err_json.get("error")
            if isinstance(err, dict) and err.get("message"):
                return f"HTTP {exc.response.status_code}: {err['message']}"
            if err_json.get("message"):
                return f"HTTP {exc.response.status_code}: {err_json['message']}"
    except Exception:
        pass
    return f"HTTP {exc.response.status_code}: {exc.response.text[:180]}"


def test_llm_connectivity() -> Dict:
    if settings.LLM_PROVIDER == "local_extractive":
        return {"ok": True, "provider": "local_extractive", "message": "本地离线原文溯源引擎就绪（零外部依赖）"}
    if settings.LLM_PROVIDER == "openai_compat":
        if not settings.LLM_API_KEY:
            return {"ok": False, "provider": "openai_compat", "message": "尚未填写 LLM API Key（当前问答会自动优雅降级为离线溯源模式）"}
        t0 = time.perf_counter()
        try:
            content, reasoning, usage, provider = _post_openai_compat(
                [{"role": "user", "content": "请只回复：连通正常"}],
                thinking_level=settings.DEFAULT_THINKING_LEVEL,
                default_temp=0.1,
            )
            ms = int((time.perf_counter() - t0) * 1000)
            think_info = f"含思考链 {usage.reasoning_tokens} tok" if reasoning else "极速直出"
            return {
                "ok": True,
                "provider": provider,
                "message": f"云端模型 {settings.LLM_MODEL} 连通成功（{think_info}，共 {usage.total_tokens} tok，耗时 {ms}ms，返回：{content[:24]}）",
            }
        except httpx.HTTPStatusError as exc:
            return {"ok": False, "provider": f"openai_compat:{settings.LLM_MODEL}", "message": f"接口鉴权或模型名异常：{_extract_http_error(exc)}"}
        except Exception as exc:
            return {"ok": False, "provider": f"openai_compat:{settings.LLM_MODEL}", "message": f"云端接口连通失败：{type(exc).__name__}: {exc}"}
    if settings.LLM_PROVIDER == "ollama":
        try:
            with httpx.Client(timeout=6.0, trust_env=False) as client:
                r = client.get(f"{settings.OLLAMA_BASE_URL.rstrip('/')}/api/tags")
                r.raise_for_status()
            return {"ok": True, "provider": f"ollama:{settings.OLLAMA_MODEL}", "message": f"本地 Ollama 服务 ({settings.OLLAMA_BASE_URL}) 连通正常"}
        except Exception as exc:
            return {"ok": False, "provider": f"ollama:{settings.OLLAMA_MODEL}", "message": f"无法连接本地 Ollama：{exc}"}
    return {"ok": False, "provider": settings.LLM_PROVIDER, "message": "未知模型通道"}


def _stream_openai_compat_events(
    messages: List[Dict[str, str]],
    thinking_level: str,
    default_temp: float = 0.1,
) -> Iterator[Dict]:
    """
    真实 OpenAI 兼容 / DeepSeek 流式生成器，逐块产出:
    - {"type": "reasoning_delta", "delta": "..."}
    - {"type": "content_delta", "delta": "..."}
    - {"type": "stream_end", "answer": "...", "reasoning_content": "...", "usage": TokenUsage, "provider_used": "..."}
    """
    profile = get_thinking_profile(thinking_level)
    thinking_enabled = bool(profile["thinking_enabled"])
    url = f"{settings.LLM_BASE_URL.rstrip('/')}/chat/completions"
    headers = {
        "Authorization": f"Bearer {settings.LLM_API_KEY}",
        "Content-Type": "application/json",
    }

    is_reasoner_model = "reasoner" in settings.LLM_MODEL.lower() or "r1" in settings.LLM_MODEL.lower()

    def _build_payload(include_thinking_fields: bool) -> Dict:
        p: Dict = {
            "model": settings.LLM_MODEL,
            "max_tokens": profile["max_tokens"],
            "messages": messages,
            "stream": True,
            "stream_options": {"include_usage": True},
        }
        if include_thinking_fields:
            if thinking_enabled:
                p["thinking"] = {"type": "enabled"}
                if profile["reasoning_effort"]:
                    p["reasoning_effort"] = profile["reasoning_effort"]
            elif not is_reasoner_model:
                p["thinking"] = {"type": "disabled"}
                p["temperature"] = default_temp
        elif not is_reasoner_model:
            p["temperature"] = default_temp
        return p

    timeout_sec = max(settings.LLM_TIMEOUT_SEC, 65.0 if thinking_level == "high" else 45.0)
    full_content: List[str] = []
    full_reasoning: List[str] = []
    final_usage: Optional[TokenUsage] = None

    with _build_cloud_httpx_client(timeout_sec) as client:
        for attempt_thinking in (True, False):
            payload = _build_payload(attempt_thinking)
            with client.stream("POST", url, headers=headers, json=payload) as resp:
                if resp.status_code in (400, 422) and attempt_thinking:
                    # 第三方非 DeepSeek 兼容端点若不支持 thinking/reasoning_effort，剥离重试
                    continue
                resp.raise_for_status()
                for raw_line in resp.iter_lines():
                    if not raw_line:
                        continue
                    line = raw_line.strip()
                    if not line.startswith("data:"):
                        continue
                    data_str = line[5:].strip()
                    if data_str == "[DONE]":
                        break
                    try:
                        chunk = json.loads(data_str)
                    except Exception:
                        continue
                    if chunk.get("usage"):
                        final_usage = _parse_usage(chunk, thinking_enabled)
                    choices = chunk.get("choices") or []
                    if not choices:
                        continue
                    delta = choices[0].get("delta") or {}
                    r_delta = delta.get("reasoning_content")
                    if r_delta:
                        full_reasoning.append(r_delta)
                        yield {"type": "reasoning_delta", "delta": r_delta}
                    c_delta = delta.get("content")
                    if c_delta:
                        full_content.append(c_delta)
                        yield {"type": "content_delta", "delta": c_delta}
                break

    answer_text = "".join(full_content).strip()
    reasoning_text = "".join(full_reasoning).strip() or None
    if final_usage is None:
        # 兜底估算（若兼容端点未返回 stream usage）
        est_prompt = max(1, sum(len(m["content"]) for m in messages) // 2)
        est_reason = len(reasoning_text or "") // 2
        est_comp = max(1, len(answer_text) // 2 + est_reason)
        final_usage = _parse_usage(
            {
                "usage": {
                    "prompt_tokens": est_prompt,
                    "completion_tokens": est_comp,
                    "total_tokens": est_prompt + est_comp,
                    "completion_tokens_details": {"reasoning_tokens": est_reason},
                }
            },
            thinking_enabled,
        )
    yield {
        "type": "stream_end",
        "answer": answer_text,
        "reasoning_content": reasoning_text,
        "usage": final_usage,
        "provider_used": f"openai_compat:{settings.LLM_MODEL}",
    }


def _stream_local_chunks(text: str, provider_used: str) -> Iterator[Dict]:
    """离线/降级模式平滑分块流式输出，确保前端流式协议完全一致。"""
    step = 18
    for i in range(0, len(text), step):
        yield {"type": "content_delta", "delta": text[i : i + step]}
    yield {
        "type": "stream_end",
        "answer": text,
        "reasoning_content": None,
        "usage": None,
        "provider_used": provider_used,
    }


def stream_grounded_answer(
    question: str,
    citations: List[CitationItem],
    force_extractive: bool = False,
    thinking_level: Optional[str] = None,
) -> Iterator[Dict]:
    lv = normalize_thinking_level(thinking_level)
    if force_extractive or settings.LLM_PROVIDER == "local_extractive":
        res = _local_provider.generate(question, citations, lv)
        yield from _stream_local_chunks(res.answer or "", "local_extractive")
        return

    if settings.LLM_PROVIDER == "openai_compat" and settings.LLM_API_KEY:
        messages = [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": _build_user_prompt(question, citations, lv)},
        ]
        try:
            yield from _stream_openai_compat_events(messages, lv, default_temp=0.1)
            return
        except Exception as exc:
            logger.warning("OpenAI-compat streaming failed, falling back to local_extractive: %s", exc)
            fb = _local_provider.generate(question, citations, lv)
            yield from _stream_local_chunks(fb.answer or "", "local_extractive(fallback)")
            return

    if settings.LLM_PROVIDER == "ollama":
        try:
            res = _ollama_provider.generate(question, citations, lv)
            yield from _stream_local_chunks(res.answer or "", res.provider_used)
            return
        except Exception as exc:
            logger.warning("Ollama call failed, falling back: %s", exc)
            fb = _local_provider.generate(question, citations, lv)
            yield from _stream_local_chunks(fb.answer or "", "local_extractive(fallback)")
            return

    res = _local_provider.generate(question, citations, lv)
    yield from _stream_local_chunks(res.answer or "", "local_extractive")


def stream_raw_llm_chat(
    system_prompt: str,
    user_prompt: str,
    history: Optional[List[Dict[str, str]]] = None,
    thinking_level: Optional[str] = None,
    fallback_text: Optional[str] = None,
) -> Iterator[Dict]:
    lv = normalize_thinking_level(thinking_level)
    messages: List[Dict[str, str]] = [{"role": "system", "content": system_prompt}]
    if history:
        messages.extend(history[-6:])
    messages.append({"role": "user", "content": user_prompt})

    if settings.LLM_PROVIDER == "openai_compat" and settings.LLM_API_KEY:
        try:
            yield from _stream_openai_compat_events(messages, lv, default_temp=0.3)
            return
        except Exception as exc:
            logger.warning("Direct cloud LLM streaming failed: %s", exc)

    if fallback_text:
        yield from _stream_local_chunks(fallback_text, "intent_router")
    else:
        yield {"type": "stream_end", "answer": None, "reasoning_content": None, "usage": None, "provider_used": "local_extractive"}
