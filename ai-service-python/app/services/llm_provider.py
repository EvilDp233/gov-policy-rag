from __future__ import annotations

from abc import ABC, abstractmethod
from typing import List, Tuple

import httpx

from app.core.config import settings
from app.schemas.models import CitationItem


SYSTEM_PROMPT = (
    "你是政企制度合规智能问答助手（GovPolicyRAG）。"
    "请严格遵守以下合规红线：\n"
    "1. 只能依据下面提供的【已授权制度原文片段】作答，绝对禁止编造、推测或补充原文未提及的金额、比例、期限或审批流程。\n"
    "2. 回答开头或关键结论处必须明确标明引用来源，格式为《制度名称》第X条。\n"
    "3. 回答要条理清晰、精炼严谨，重点数字和红线要求可加粗突出。\n"
    "4. 如果提供的原文片段不足以回答该问题，请直接明确说明“当前权限范围内的有效制度中未检索到明确依据”。"
)


def _build_user_prompt(question: str, citations: List[CitationItem]) -> str:
    ctx_blocks = []
    for idx, c in enumerate(citations[:4], start=1):
        ctx_blocks.append(
            f"[引用{idx}] 《{c.doc_title}》({c.doc_code}) | {c.chapter} | {c.article_no} | 相关度:{c.score:.2f}\n"
            f"原文：{c.snippet}"
        )
    context_text = "\n\n".join(ctx_blocks)
    return f"【已授权制度原文片段】\n{context_text}\n\n【用户提问】\n{question}\n\n请基于以上原文给出严谨合规解答："


class BaseLLMProvider(ABC):
    name: str = "base"

    @abstractmethod
    def generate(self, question: str, citations: List[CitationItem]) -> str:
        raise NotImplementedError


class LocalExtractiveProvider(BaseLLMProvider):
    """零依赖确定性原文溯源合成器（无外部 API Key / 离线演示 / 评测基线使用）。"""

    name = "local_extractive"

    def generate(self, question: str, citations: List[CitationItem]) -> str:
        if not citations:
            return "未在您当前权限范围内的有效制度中检索到相关依据，请确认问题范围或联系对应业务部门核实。"

        primary = citations[0]
        lines = [
            f"根据 **《{primary.doc_title}》{primary.article_no}**（{primary.chapter}）相关规定：",
            "",
            f"> {primary.snippet}",
        ]
        # 若第二条引用也具有较高相关性，作为补充依据列出
        if len(citations) > 1 and citations[1].score >= max(0.30, primary.score * 0.72):
            sec = citations[1]
            lines.extend(
                [
                    "",
                    f"补充参考 **《{sec.doc_title}》{sec.article_no}**（{sec.chapter}）：",
                    f"> {sec.snippet}",
                ]
            )
        lines.append("")
        lines.append("（注：当前由本地离线原文溯源模式生成，所有结论均严格锚定已授权制度条款；配置 `.env` 中的云端 API Key 或本地 Ollama 后可启用大模型语义归纳。）")
        return "\n".join(lines)


class OpenAICompatProvider(BaseLLMProvider):
    """云端 OpenAI 兼容协议适配器（支持 DeepSeek / 通义千问 / Gemini 兼容端点）。"""

    name = "openai_compat"

    def generate(self, question: str, citations: List[CitationItem]) -> str:
        url = f"{settings.LLM_BASE_URL}/chat/completions"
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
        with httpx.Client(timeout=settings.LLM_TIMEOUT_SEC) as client:
            resp = client.post(url, headers=headers, json=payload)
            resp.raise_for_status()
            data = resp.json()
            return data["choices"][0]["message"]["content"].strip()


class OllamaProvider(BaseLLMProvider):
    """本地私有化 Ollama 开源模型适配器（满足内网数据不出域部署要求）。"""

    name = "ollama"

    def generate(self, question: str, citations: List[CitationItem]) -> str:
        url = f"{settings.OLLAMA_BASE_URL}/api/chat"
        payload = {
            "model": settings.OLLAMA_MODEL,
            "stream": False,
            "options": {"temperature": 0.1},
            "messages": [
                {"role": "system", "content": SYSTEM_PROMPT},
                {"role": "user", "content": _build_user_prompt(question, citations)},
            ],
        }
        with httpx.Client(timeout=settings.LLM_TIMEOUT_SEC) as client:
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
    返回: (answer_text, actual_provider_name)
    """
    if force_extractive or settings.LLM_PROVIDER == "local_extractive":
        return _local_provider.generate(question, citations), "local_extractive"

    if settings.LLM_PROVIDER == "openai_compat":
        if not settings.LLM_API_KEY:
            return _local_provider.generate(question, citations), "local_extractive"
        try:
            return _openai_provider.generate(question, citations), f"openai_compat:{settings.LLM_MODEL}"
        except Exception:
            return _local_provider.generate(question, citations), "local_extractive(fallback)"

    if settings.LLM_PROVIDER == "ollama":
        try:
            return _ollama_provider.generate(question, citations), f"ollama:{settings.OLLAMA_MODEL}"
        except Exception:
            return _local_provider.generate(question, citations), "local_extractive(fallback)"

    return _local_provider.generate(question, citations), "local_extractive"
