from __future__ import annotations

import logging
import os
import time
import urllib.request
from abc import ABC, abstractmethod
from typing import Dict, List, Optional, Tuple

import httpx

from app.core.config import settings
from app.schemas.models import CitationItem

logger = logging.getLogger(__name__)

SYSTEM_PROMPT = (
    "你是政企制度合规智能问答助手（GovPolicyRAG）。"
    "请严格遵守以下合规红线：\n"
    "1. 只能依据下面提供的【已授权制度原文片段】作答，绝对禁止编造、推测或补充原文未提及的金额、比例、期限或审批流程。\n"
    "2. 回答开头或关键结论处必须明确标明引用来源，格式为《制度名称》第X条。\n"
    "3. 使用结构化 Markdown 输出（### 核心结论 + 分点依据 + 合规提醒），重点数字、金额、比例和红线要求必须用 **加粗** 突出。\n"
    "4. 如果提供的原文片段不足以回答该问题，请直接明确说明“当前权限范围内的有效制度中未检索到明确依据”。"
)


def _resolve_proxy_url() -> Optional[str]:
    """
    修复 Windows 系统代理在 Python urllib.request.getproxies() 中将本地 HTTP 代理错误标记为
    https://127.0.0.1:PORT 导致 httpx TLS-in-TLS 握手失败（_ssl.c EOF）的问题。
    """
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


def _build_user_prompt(question: str, citations: List[CitationItem]) -> str:
    ctx_blocks = []
    for idx, c in enumerate(citations[:4], start=1):
        ctx_blocks.append(
            f"[引用{idx}] 《{c.doc_title}》({c.doc_code}) | {c.chapter} | {c.article_no} | 相关度:{c.score:.2f}\n"
            f"原文：{c.snippet}"
        )
    context_text = "\n\n".join(ctx_blocks)
    return f"【已授权制度原文片段】\n{context_text}\n\n【用户提问】\n{question}\n\n请基于以上原文给出结构化、严谨合规解答："


class BaseLLMProvider(ABC):
    name: str = "base"

    @abstractmethod
    def generate(self, question: str, citations: List[CitationItem]) -> str:
        raise NotImplementedError


class LocalExtractiveProvider(BaseLLMProvider):
    """零依赖确定性结构化原文溯源合成器（无外部 API Key / 离线演示 / 评测基线使用）。"""

    name = "local_extractive"

    def generate(self, question: str, citations: List[CitationItem]) -> str:
        if not citations:
            return "未在您当前权限范围内的有效制度中检索到相关依据，请确认问题范围或联系对应业务部门核实。"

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
                "*提示：以上内容严格锚定已授权制度原文生成（防幻觉模式），可点击右侧溯源卡片打开完整制度全文并高亮定位该条。*",
            ]
        )
        return "\n".join(lines)


class OpenAICompatProvider(BaseLLMProvider):
    """云端 OpenAI 兼容协议适配器（支持 DeepSeek / 通义千问 / Gemini 兼容端点）。"""

    name = "openai_compat"

    def generate(self, question: str, citations: List[CitationItem]) -> str:
        url = f"{settings.LLM_BASE_URL.rstrip('/')}/chat/completions"
        headers = {
            "Authorization": f"Bearer {settings.LLM_API_KEY}",
            "Content-Type": "application/json",
        }
        payload = {
            "model": settings.LLM_MODEL,
            "temperature": 0.1,
            "messages": [
                {"role": "system", "content": SYSTEM_PROMPT},
                {"role": "user", "content": _build_user_prompt(question, citations)},
            ],
        }
        with _build_cloud_httpx_client(settings.LLM_TIMEOUT_SEC) as client:
            resp = client.post(url, headers=headers, json=payload)
            resp.raise_for_status()
            data = resp.json()
            return data["choices"][0]["message"]["content"].strip()


class OllamaProvider(BaseLLMProvider):
    """本地私有化 Ollama 开源模型适配器（满足内网数据不出域部署要求）。"""

    name = "ollama"

    def generate(self, question: str, citations: List[CitationItem]) -> str:
        url = f"{settings.OLLAMA_BASE_URL.rstrip('/')}/api/chat"
        payload = {
            "model": settings.OLLAMA_MODEL,
            "stream": False,
            "options": {"temperature": 0.1},
            "messages": [
                {"role": "system", "content": SYSTEM_PROMPT},
                {"role": "user", "content": _build_user_prompt(question, citations)},
            ],
        }
        with httpx.Client(timeout=settings.LLM_TIMEOUT_SEC, trust_env=False) as client:
            resp = client.post(url, json=payload)
            resp.raise_for_status()
            data = resp.json()
            return data["message"]["content"].strip()


_local_provider = LocalExtractiveProvider()
_openai_provider = OpenAICompatProvider()
_ollama_provider = OllamaProvider()


def generate_grounded_answer(
    question: str,
    citations: List[CitationItem],
    force_extractive: bool = False,
) -> Tuple[str, str]:
    """
    通过统一适配器生成带原文溯源的回答；
    若未配置外部 Key 或远端不可用，优雅降级至 LocalExtractiveProvider。
    """
    if force_extractive or settings.LLM_PROVIDER == "local_extractive":
        return _local_provider.generate(question, citations), "local_extractive"

    if settings.LLM_PROVIDER == "openai_compat":
        if not settings.LLM_API_KEY:
            return _local_provider.generate(question, citations), "local_extractive"
        try:
            return _openai_provider.generate(question, citations), f"openai_compat:{settings.LLM_MODEL}"
        except Exception as exc:
            logger.warning("OpenAI-compat call failed, falling back to local_extractive: %s", exc)
            return _local_provider.generate(question, citations), "local_extractive(fallback)"

    if settings.LLM_PROVIDER == "ollama":
        try:
            return _ollama_provider.generate(question, citations), f"ollama:{settings.OLLAMA_MODEL}"
        except Exception as exc:
            logger.warning("Ollama call failed, falling back to local_extractive: %s", exc)
            return _local_provider.generate(question, citations), "local_extractive(fallback)"

    return _local_provider.generate(question, citations), "local_extractive"


def call_raw_llm_chat(
    system_prompt: str,
    user_prompt: str,
    history: Optional[List[Dict[str, str]]] = None,
) -> Tuple[Optional[str], str]:
    """
    当已配置真实云端 API Key 或 Ollama 时，用于自然寒暄、系统状态说明与通用协作问答；
    未配置或异常时返回 (None, 'local_extractive') 由上层回退确定性模板。
    """
    messages: List[Dict[str, str]] = [{"role": "system", "content": system_prompt}]
    if history:
        messages.extend(history[-6:])
    messages.append({"role": "user", "content": user_prompt})

    if settings.LLM_PROVIDER == "openai_compat" and settings.LLM_API_KEY:
        try:
            url = f"{settings.LLM_BASE_URL.rstrip('/')}/chat/completions"
            headers = {
                "Authorization": f"Bearer {settings.LLM_API_KEY}",
                "Content-Type": "application/json",
            }
            payload = {"model": settings.LLM_MODEL, "temperature": 0.3, "messages": messages}
            with _build_cloud_httpx_client(settings.LLM_TIMEOUT_SEC) as client:
                resp = client.post(url, headers=headers, json=payload)
                resp.raise_for_status()
                text = resp.json()["choices"][0]["message"]["content"].strip()
                return text, f"openai_compat:{settings.LLM_MODEL}"
        except Exception as exc:
            logger.warning("Direct cloud LLM chat failed: %s", exc)
            return None, "local_extractive(fallback)"

    if settings.LLM_PROVIDER == "ollama":
        try:
            url = f"{settings.OLLAMA_BASE_URL.rstrip('/')}/api/chat"
            payload = {"model": settings.OLLAMA_MODEL, "stream": False, "options": {"temperature": 0.3}, "messages": messages}
            with httpx.Client(timeout=settings.LLM_TIMEOUT_SEC, trust_env=False) as client:
                resp = client.post(url, json=payload)
                resp.raise_for_status()
                text = resp.json()["message"]["content"].strip()
                return text, f"ollama:{settings.OLLAMA_MODEL}"
        except Exception as exc:
            logger.warning("Direct Ollama chat failed: %s", exc)
            return None, "local_extractive(fallback)"

    return None, "local_extractive"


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
    """供配置中心一键检测当前模型通道连通性。"""
    if settings.LLM_PROVIDER == "local_extractive":
        return {"ok": True, "provider": "local_extractive", "message": "本地离线原文溯源引擎就绪（零外部依赖）"}
    if settings.LLM_PROVIDER == "openai_compat":
        if not settings.LLM_API_KEY:
            return {"ok": False, "provider": "openai_compat", "message": "尚未填写 LLM API Key（当前问答会自动优雅降级为离线溯源模式）"}
        t0 = time.perf_counter()
        try:
            url = f"{settings.LLM_BASE_URL.rstrip('/')}/chat/completions"
            headers = {"Authorization": f"Bearer {settings.LLM_API_KEY}", "Content-Type": "application/json"}
            payload = {
                "model": settings.LLM_MODEL,
                "max_tokens": 20,
                "messages": [{"role": "user", "content": "请只回复：连通正常"}],
            }
            with _build_cloud_httpx_client(15.0) as client:
                r = client.post(url, headers=headers, json=payload)
                r.raise_for_status()
                reply = r.json()["choices"][0]["message"]["content"].strip()
            ms = int((time.perf_counter() - t0) * 1000)
            return {
                "ok": True,
                "provider": f"openai_compat:{settings.LLM_MODEL}",
                "message": f"云端模型 {settings.LLM_MODEL} 连通成功（耗时 {ms}ms，返回：{reply[:30]}）",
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
