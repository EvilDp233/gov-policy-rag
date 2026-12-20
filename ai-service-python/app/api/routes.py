from __future__ import annotations

from pathlib import Path
from typing import Dict, List, Optional
from fastapi import APIRouter, Depends, Header, HTTPException
from fastapi.responses import StreamingResponse

from app.core.config import settings
from app.core.security import verify_internal_token
from app.schemas.models import (
    ChunkItem,
    ComplianceReviewRequest,
    EvalRunRequest,
    EvalRunResponse,
    IndexStatusRequest,
    IndexUpsertRequest,
    IndexUpsertResponse,
    RagQueryRequest,
    RagQueryResponse,
    RuntimeConfigUpdate,
)
from app.services.chunker import split_policy_into_chunks
from app.services.compliance_reviewer import compliance_reviewer
from app.services.embedder import embedder
from app.services.evaluator import offline_evaluator
from app.services.llm_provider import test_llm_connectivity
from app.services.parser import extract_text_from_input
from app.services.rag_pipeline import rag_pipeline
from app.storage.chunk_store import chunk_store

router = APIRouter(prefix="/internal/v1", tags=["internal-ai"])


def _masked_key(key: str) -> str:
    if not key:
        return ""
    if len(key) <= 8:
        return "****"
    return f"{key[:4]}****{key[-4:]}"


@router.get("/health")
def health() -> Dict:
    return {
        "status": "UP",
        "service": settings.APP_NAME,
        "version": settings.APP_VERSION,
        "storage_backend": settings.STORAGE_BACKEND,
        "llm_provider": settings.LLM_PROVIDER,
        "llm_model": settings.LLM_MODEL if settings.LLM_PROVIDER == "openai_compat" else settings.OLLAMA_MODEL,
        "has_api_key": bool(settings.LLM_API_KEY),
        "chunk_count": chunk_store.count_chunks(),
        "refusal_threshold": settings.REFUSAL_THRESHOLD,
        "default_thinking_level": settings.DEFAULT_THINKING_LEVEL,
    }


@router.get("/config", dependencies=[Depends(verify_internal_token)])
def get_runtime_config() -> Dict:
    return {
        "llm_provider": settings.LLM_PROVIDER,
        "llm_base_url": settings.LLM_BASE_URL,
        "llm_api_key_masked": _masked_key(settings.LLM_API_KEY),
        "has_api_key": bool(settings.LLM_API_KEY),
        "llm_model": settings.LLM_MODEL,
        "ollama_base_url": settings.OLLAMA_BASE_URL,
        "ollama_model": settings.OLLAMA_MODEL,
        "refusal_threshold": settings.REFUSAL_THRESHOLD,
        "default_thinking_level": settings.DEFAULT_THINKING_LEVEL,
        "storage_backend": settings.STORAGE_BACKEND,
    }


def _persist_local_env() -> None:
    """将管理员在配置中心修改的模型参数同步落盘到本地 .env（已在 .gitignore 中屏蔽，重启不丢失）。"""
    env_path = Path(__file__).resolve().parents[3] / ".env"
    updates = {
        "LLM_PROVIDER": settings.LLM_PROVIDER,
        "LLM_BASE_URL": settings.LLM_BASE_URL,
        "LLM_API_KEY": settings.LLM_API_KEY,
        "LLM_MODEL": settings.LLM_MODEL,
        "OLLAMA_BASE_URL": settings.OLLAMA_BASE_URL,
        "OLLAMA_MODEL": settings.OLLAMA_MODEL,
        "REFUSAL_THRESHOLD": str(settings.REFUSAL_THRESHOLD),
        "DEFAULT_THINKING_LEVEL": settings.DEFAULT_THINKING_LEVEL,
    }
    lines: List[str] = []
    seen = set()
    if env_path.exists():
        for raw in env_path.read_text(encoding="utf-8").splitlines():
            stripped = raw.strip()
            if stripped and not stripped.startswith("#") and "=" in stripped:
                k = stripped.split("=", 1)[0].strip()
                if k in updates:
                    lines.append(f"{k}={updates[k]}")
                    seen.add(k)
                    continue
            lines.append(raw)
    for k, v in updates.items():
        if k not in seen:
            lines.append(f"{k}={v}")
    env_path.write_text("\n".join(lines) + "\n", encoding="utf-8")


@router.put("/config", dependencies=[Depends(verify_internal_token)])
def update_runtime_config(req: RuntimeConfigUpdate) -> Dict:
    if req.llm_provider is not None:
        settings.LLM_PROVIDER = req.llm_provider
    if req.llm_base_url is not None and req.llm_base_url.strip():
        settings.LLM_BASE_URL = req.llm_base_url.strip().rstrip("/")
    if req.llm_api_key is not None and req.llm_api_key.strip() and "****" not in req.llm_api_key:
        settings.LLM_API_KEY = req.llm_api_key.strip()
    if req.llm_model is not None and req.llm_model.strip():
        settings.LLM_MODEL = req.llm_model.strip()
    if req.ollama_base_url is not None and req.ollama_base_url.strip():
        settings.OLLAMA_BASE_URL = req.ollama_base_url.strip().rstrip("/")
    if req.ollama_model is not None and req.ollama_model.strip():
        settings.OLLAMA_MODEL = req.ollama_model.strip()
    if req.refusal_threshold is not None:
        settings.REFUSAL_THRESHOLD = float(req.refusal_threshold)
    if req.default_thinking_level is not None:
        settings.DEFAULT_THINKING_LEVEL = req.default_thinking_level
    _persist_local_env()
    return get_runtime_config()


@router.post("/config/test-llm", dependencies=[Depends(verify_internal_token)])
def test_llm() -> Dict:
    return test_llm_connectivity()


@router.post("/index/upsert", response_model=IndexUpsertResponse, dependencies=[Depends(verify_internal_token)])
def upsert_document(req: IndexUpsertRequest) -> IndexUpsertResponse:
    try:
        full_text = extract_text_from_input(req.content_text, req.file_base64, req.file_format)
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"Document parsing failed: {exc}")

    chunks = split_policy_into_chunks(
        doc_id=req.doc_id,
        doc_code=req.doc_code,
        doc_title=req.doc_title,
        department=req.department,
        security_level=req.security_level,
        status=req.status,
        text=full_text,
    )
    for c in chunks:
        embed_input = f"{c['doc_title']} {c['chapter']} {c['article_no']} {c['content']}"
        c["embedding"] = embedder.embed(embed_input)

    count = chunk_store.replace_document_chunks(req.doc_id, chunks)
    preview = [
        ChunkItem(
            chunk_id=c["chunk_id"],
            doc_id=c["doc_id"],
            doc_code=c["doc_code"],
            doc_title=c["doc_title"],
            department=c["department"],
            security_level=c["security_level"],
            status=c["status"],
            chapter=c["chapter"],
            article_no=c["article_no"],
            chunk_index=c["chunk_index"],
            content=c["content"],
        )
        for c in chunks[:5]
    ]
    return IndexUpsertResponse(
        doc_id=req.doc_id,
        chunk_count=count,
        extracted_text_length=len(full_text),
        extracted_text=full_text,
        chunks_preview=preview,
    )


@router.post("/index/status", dependencies=[Depends(verify_internal_token)])
def update_index_status(req: IndexStatusRequest) -> Dict:
    updated = chunk_store.update_document_status(req.doc_id, req.status)
    return {"doc_id": req.doc_id, "status": req.status, "updated_chunks": updated}


@router.delete("/index/{doc_id}", dependencies=[Depends(verify_internal_token)])
def delete_index(doc_id: int) -> Dict:
    deleted = chunk_store.delete_document_chunks(doc_id)
    return {"doc_id": doc_id, "deleted_chunks": deleted}


@router.get("/index/{doc_id}/chunks", response_model=List[ChunkItem], dependencies=[Depends(verify_internal_token)])
def list_chunks(doc_id: int) -> List[ChunkItem]:
    rows = chunk_store.list_document_chunks(doc_id)
    return [ChunkItem(**r) for r in rows]


@router.post("/rag/query", response_model=RagQueryResponse, dependencies=[Depends(verify_internal_token)])
def rag_query(
    req: RagQueryRequest,
    x_trace_id: Optional[str] = Header(default=None, alias="X-Trace-Id"),
) -> RagQueryResponse:
    if x_trace_id and not req.trace_id:
        req.trace_id = x_trace_id
    return rag_pipeline.query(req)


@router.post("/rag/query/stream", dependencies=[Depends(verify_internal_token)])
def rag_query_stream(
    req: RagQueryRequest,
    x_trace_id: Optional[str] = Header(default=None, alias="X-Trace-Id"),
) -> StreamingResponse:
    if x_trace_id and not req.trace_id:
        req.trace_id = x_trace_id
    return StreamingResponse(
        rag_pipeline.stream_query(req),
        media_type="text/event-stream",
        headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"},
    )


@router.post("/eval/run", response_model=EvalRunResponse, dependencies=[Depends(verify_internal_token)])
def run_evaluation(req: EvalRunRequest) -> EvalRunResponse:
    try:
        return offline_evaluator.run(top_k=req.top_k)
    except FileNotFoundError as exc:
        raise HTTPException(status_code=404, detail=str(exc))


@router.post("/review/analyze", dependencies=[Depends(verify_internal_token)])
def analyze_compliance_review(req: ComplianceReviewRequest) -> Dict:
    try:
        text = extract_text_from_input(req.content_text, req.file_base64, req.file_format)
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"待审文档解析失败: {exc}")
    result = compliance_reviewer.review(
        title=req.title,
        doc_type=req.doc_type,
        content_text=text,
        auth=req.auth_context,
        thinking_level=req.thinking_level,
        force_extractive=req.force_extractive,
    )
    result["extracted_text"] = text
    return result
