from __future__ import annotations

from fastapi import FastAPI

from app.api.routes import router as internal_router
from app.core.config import settings

app = FastAPI(
    title=settings.APP_NAME,
    version=settings.APP_VERSION,
    description="GovPolicyRAG 内部 AI & RAG 微服务（条款切分 / Pre-Filtering 混合检索 / 原文溯源 / 离线评测）",
)

app.include_router(internal_router)


@app.get("/")
def root():
    return {"service": settings.APP_NAME, "status": "UP", "docs": "/docs"}
