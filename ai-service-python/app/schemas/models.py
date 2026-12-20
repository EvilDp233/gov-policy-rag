from __future__ import annotations

from typing import Dict, List, Optional
from pydantic import BaseModel, Field


class AuthContext(BaseModel):
    user_id: int
    role: str = Field(..., description="EMPLOYEE | MANAGER | ADMIN")
    department: str = Field(..., description="RD | PROCUREMENT | FINANCE | INFOSEC | ALL")
    clearance_level: int = Field(..., ge=1, le=3, description="1=PUBLIC, 2=INTERNAL, 3=CONFIDENTIAL")


class HistoryTurn(BaseModel):
    role: str = Field(..., pattern="^(user|assistant)$")
    content: str


class IndexUpsertRequest(BaseModel):
    doc_id: int
    doc_code: str
    doc_title: str
    department: str
    security_level: int = Field(..., ge=1, le=3)
    status: str = Field(default="ACTIVE")
    content_text: Optional[str] = None
    file_base64: Optional[str] = None
    file_format: Optional[str] = "md"


class ChunkItem(BaseModel):
    chunk_id: str
    doc_id: int
    doc_code: str
    doc_title: str
    department: str
    security_level: int
    status: str
    chapter: str
    article_no: str
    chunk_index: int
    content: str


class IndexUpsertResponse(BaseModel):
    doc_id: int
    chunk_count: int
    extracted_text_length: int
    extracted_text: Optional[str] = None
    chunks_preview: List[ChunkItem] = Field(default_factory=list)


class IndexStatusRequest(BaseModel):
    doc_id: int
    status: str = Field(..., pattern="^(ACTIVE|INACTIVE)$")


class RagQueryRequest(BaseModel):
    question: str = Field(..., min_length=1, max_length=2000)
    auth_context: AuthContext
    strategy: str = Field(default="hybrid_rerank", pattern="^(hybrid_rerank|vector_only|bm25_only)$")
    qa_mode: str = Field(default="strict", pattern="^(strict|general)$")
    thinking_level: Optional[str] = Field(default=None, pattern="^(off|low|medium|high)$")
    top_k: int = Field(default=5, ge=1, le=10)
    trace_id: Optional[str] = None
    force_extractive: bool = False
    history: List[HistoryTurn] = Field(default_factory=list)


class CitationItem(BaseModel):
    chunk_id: str
    doc_id: int
    doc_code: str
    doc_title: str
    department: str
    security_level: int
    chapter: str
    article_no: str
    snippet: str
    score: float


class PipelineStep(BaseModel):
    step: str
    status: str  # ok | warn | blocked
    detail: str
    duration_ms: int = 0


class TokenUsage(BaseModel):
    prompt_tokens: int = 0
    completion_tokens: int = 0
    reasoning_tokens: int = 0
    total_tokens: int = 0
    estimated_cost_cny: float = 0.0


class RagQueryResponse(BaseModel):
    trace_id: str
    intent: str = "policy_qa"  # greeting | capability_help | policy_qa | general_chat
    rewritten_query: Optional[str] = None
    answer: str
    reasoning_content: Optional[str] = None
    thinking_level: str = "medium"
    refused: bool
    refusal_reason: Optional[str] = None
    retrieval_strategy: str
    llm_provider: str
    latency_ms: int
    authorized_pool_size: int = 0
    max_confidence: float = 0.0
    usage: Optional[TokenUsage] = None
    citations: List[CitationItem] = Field(default_factory=list)
    pipeline_steps: List[PipelineStep] = Field(default_factory=list)


class RuntimeConfigUpdate(BaseModel):
    llm_provider: Optional[str] = Field(default=None, pattern="^(openai_compat|ollama|local_extractive)$")
    llm_base_url: Optional[str] = None
    llm_api_key: Optional[str] = None
    llm_model: Optional[str] = None
    ollama_base_url: Optional[str] = None
    ollama_model: Optional[str] = None
    refusal_threshold: Optional[float] = Field(default=None, ge=0.1, le=0.9)
    default_thinking_level: Optional[str] = Field(default=None, pattern="^(off|low|medium|high)$")


class StrategyMetrics(BaseModel):
    strategy: str
    normal_count: int
    rbac_count: int
    out_of_scope_count: int
    recall_at_5: float
    mrr_at_5: float
    citation_accuracy: float
    rbac_block_rate: float
    refusal_accuracy: float
    p95_latency_ms: float
    avg_latency_ms: float


class EvalCaseResult(BaseModel):
    case_id: str
    category: str
    question: str
    role: str
    department: str
    clearance_level: int
    strategy: str
    expected_doc_code: Optional[str] = None
    expected_article: Optional[str] = None
    expected_refused: bool
    actual_refused: bool
    top1_doc_code: Optional[str] = None
    top1_article: Optional[str] = None
    hit_at_5: bool
    passed: bool
    latency_ms: int


class EvalRunRequest(BaseModel):
    run_name: Optional[str] = None
    top_k: int = Field(default=5, ge=1, le=10)


class EvalRunResponse(BaseModel):
    dataset_size: int
    llm_provider: str
    strategies: Dict[str, StrategyMetrics]
    details: List[EvalCaseResult]


class ComplianceReviewRequest(BaseModel):
    title: str = Field(..., min_length=1, max_length=200)
    doc_type: str = Field(default="采购合同")
    content_text: Optional[str] = None
    file_base64: Optional[str] = None
    file_format: Optional[str] = "txt"
    auth_context: AuthContext
    thinking_level: str = Field(default="medium", pattern="^(off|low|medium|high)$")
    force_extractive: bool = False
