from __future__ import annotations

from typing import Dict, List, Optional
from fastapi import APIRouter, Depends, Header, HTTPException

from app.core.config import settings
from app.core.security import verify_internal_token
from app.schemas.models import (
    ChunkItem,
    EvalRunRequest,
    EvalRunResponse,
    IndexStatusRequest,
    IndexUpsertRequest,
    IndexUpsertResponse,
    RagQueryRequest,
    RagQueryResponse,
)
from app.services.chunker import split_policy_into_chunks
from app.services.embedder import embedder
from app.services.evaluator import offline_evaluator
from app.services.parser import extract_text_from_input
from app.services.rag_pipeline import rag_pipeline
from app.storage.chunk_store import chunk_store

router = APIRouter(prefix="/internal/v1", tags=["internal-ai"])


@router.get("/health")
def health() -> Dict:
    return {
        "status": "UP",
        "service": settings.APP_NAME,
        "version": settings.APP_VERSION,
        "storage_backend": settings.STORAGE_BACKEND,
        "llm_provider": settings.LLM_PROVIDER,
        "chunk_count": chunk_store.count_chunks(),
        "refusal_threshold": settings.REFUSAL_THRESHOLD,
    }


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


@router.post("/eval/run", response_model=EvalRunResponse, dependencies=[Depends(verify_internal_token)])
def run_evaluation(req: EvalRunRequest) -> EvalRunResponse:
    try:
        return offline_evaluator.run(top_k=req.top_k)
    except FileNotFoundError as exc:
        raise HTTPException(status_code=404, detail=str(exc))
