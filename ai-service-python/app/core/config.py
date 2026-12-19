from __future__ import annotations

import os
from pathlib import Path
from dotenv import load_dotenv

# 加载项目根目录或服务目录下的 .env
_SERVICE_DIR = Path(__file__).resolve().parents[2]
_REPO_ROOT = _SERVICE_DIR.parent
for _env_file in (_REPO_ROOT / ".env", _SERVICE_DIR / ".env"):
    if _env_file.exists():
        load_dotenv(dotenv_path=_env_file, override=False)


class Settings:
    """AI & RAG 微服务运行配置（兼容 Python 3.9）"""

    APP_NAME: str = "GovPolicyRAG AI Service"
    APP_VERSION: str = "1.0.0"

    INTERNAL_API_TOKEN: str = os.getenv("INTERNAL_API_TOKEN", "govrag-internal-secret-2026")
    STORAGE_BACKEND: str = os.getenv("STORAGE_BACKEND", "sqlite").lower()

    # 本地 SQLite 索引路径严格位于项目 E 盘目录下
    SQLITE_DB_PATH: str = os.getenv(
        "SQLITE_DB_PATH",
        str(_REPO_ROOT / "data" / "runtime" / "rag_index.db"),
    )
    EVAL_DATASET_PATH: str = os.getenv(
        "EVAL_DATASET_PATH",
        str(_REPO_ROOT / "data" / "eval_dataset.json"),
    )

    # 生产 pgvector 连接参数（STORAGE_BACKEND=postgres 时启用）
    POSTGRES_HOST: str = os.getenv("POSTGRES_HOST", "127.0.0.1")
    POSTGRES_PORT: int = int(os.getenv("POSTGRES_PORT", "5432"))
    POSTGRES_DB: str = os.getenv("POSTGRES_DB", "govrag")
    POSTGRES_USER: str = os.getenv("POSTGRES_USER", "govrag")
    POSTGRES_PASSWORD: str = os.getenv("POSTGRES_PASSWORD", "govrag_change_me")

    # 统一 LLM 适配器配置
    LLM_PROVIDER: str = os.getenv("LLM_PROVIDER", "openai_compat").lower()
    LLM_BASE_URL: str = os.getenv("LLM_BASE_URL", "https://api.deepseek.com/v1").rstrip("/")
    LLM_API_KEY: str = os.getenv("LLM_API_KEY", "").strip()
    LLM_MODEL: str = os.getenv("LLM_MODEL", "deepseek-chat")
    LLM_TIMEOUT_SEC: float = float(os.getenv("LLM_TIMEOUT_SEC", "25"))

    OLLAMA_BASE_URL: str = os.getenv("OLLAMA_BASE_URL", "http://127.0.0.1:11434").rstrip("/")
    OLLAMA_MODEL: str = os.getenv("OLLAMA_MODEL", "qwen2.5:7b")

    # 检索与合规拒答阈值（正常命中置信度通常 > 0.53，越权与库外问题通常 < 0.38）
    REFUSAL_THRESHOLD: float = float(os.getenv("REFUSAL_THRESHOLD", "0.45"))
    DEFAULT_THINKING_LEVEL: str = os.getenv("DEFAULT_THINKING_LEVEL", "medium").lower()
    EMBEDDING_DIM: int = int(os.getenv("EMBEDDING_DIM", "256"))


settings = Settings()
