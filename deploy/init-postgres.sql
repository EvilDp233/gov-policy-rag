-- GovPolicyRAG 生产环境 PostgreSQL 16 + pgvector 初始化脚本
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS sys_user (
    id              BIGSERIAL PRIMARY KEY,
    username        VARCHAR(64)  NOT NULL UNIQUE,
    password_hash   VARCHAR(128) NOT NULL,
    display_name    VARCHAR(64)  NOT NULL,
    role            VARCHAR(32)  NOT NULL,
    department      VARCHAR(32)  NOT NULL,
    clearance_level INT          NOT NULL,
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS policy_document (
    id              BIGSERIAL PRIMARY KEY,
    doc_code        VARCHAR(64)  NOT NULL UNIQUE,
    title           VARCHAR(200) NOT NULL,
    department      VARCHAR(32)  NOT NULL,
    security_level  INT          NOT NULL,
    version         VARCHAR(32)  NOT NULL DEFAULT 'v1.0',
    effective_date  VARCHAR(20),
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    file_name       VARCHAR(255) NOT NULL,
    file_format     VARCHAR(16)  NOT NULL,
    content_text    TEXT         NOT NULL,
    chunk_count     INT          NOT NULL DEFAULT 0,
    index_status    VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    uploader_id     BIGINT       NOT NULL REFERENCES sys_user(id),
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_doc_perm ON policy_document (status, security_level, department);

CREATE TABLE IF NOT EXISTS qa_audit_log (
    id                  BIGSERIAL PRIMARY KEY,
    trace_id            VARCHAR(64)  NOT NULL UNIQUE,
    user_id             BIGINT       NOT NULL,
    username            VARCHAR(64)  NOT NULL,
    department          VARCHAR(32)  NOT NULL,
    clearance_level     INT          NOT NULL,
    question_masked     TEXT         NOT NULL,
    desensitized        BOOLEAN      NOT NULL DEFAULT FALSE,
    desensitize_types   VARCHAR(128),
    retrieval_strategy  VARCHAR(32)  NOT NULL,
    hit_doc_ids         VARCHAR(255),
    hit_citations_json  TEXT,
    refused             BOOLEAN      NOT NULL DEFAULT FALSE,
    refusal_reason      VARCHAR(255),
    llm_provider        VARCHAR(32)  NOT NULL,
    latency_ms          INT          NOT NULL,
    feedback            VARCHAR(16),
    feedback_note       VARCHAR(500),
    thinking_level      VARCHAR(16),
    total_tokens        INT          NOT NULL DEFAULT 0,
    cache_hit           BOOLEAN      NOT NULL DEFAULT FALSE,
    slow_query          BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS qa_session (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT       NOT NULL REFERENCES sys_user(id),
    title           VARCHAR(120) NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS qa_message (
    id              BIGSERIAL PRIMARY KEY,
    session_id      BIGINT       NOT NULL REFERENCES qa_session(id) ON DELETE CASCADE,
    trace_id        VARCHAR(64),
    role            VARCHAR(16)  NOT NULL,
    content         TEXT         NOT NULL,
    meta_json       TEXT,
    feedback        VARCHAR(16),
    feedback_note   VARCHAR(500),
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_audit_created ON qa_audit_log (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_user ON qa_audit_log (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_refused ON qa_audit_log (refused);

CREATE TABLE IF NOT EXISTS eval_run (
    id              BIGSERIAL PRIMARY KEY,
    run_name        VARCHAR(128) NOT NULL,
    triggered_by    BIGINT       NOT NULL,
    dataset_size    INT          NOT NULL,
    llm_provider    VARCHAR(32)  NOT NULL,
    summary_json    TEXT         NOT NULL,
    detail_json     TEXT         NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS compliance_review (
    id                  BIGSERIAL PRIMARY KEY,
    trace_id            VARCHAR(64)  NOT NULL UNIQUE,
    user_id             BIGINT       NOT NULL,
    username            VARCHAR(64)  NOT NULL,
    department          VARCHAR(32)  NOT NULL,
    title               VARCHAR(200) NOT NULL,
    doc_type            VARCHAR(64)  NOT NULL,
    detected_amount_wan DOUBLE PRECISION,
    compliance_score    INT          NOT NULL,
    overall_risk_level  VARCHAR(16)  NOT NULL,
    high_risk_count     INT          NOT NULL DEFAULT 0,
    medium_risk_count   INT          NOT NULL DEFAULT 0,
    low_risk_count      INT          NOT NULL DEFAULT 0,
    summary             TEXT         NOT NULL,
    content_masked      TEXT         NOT NULL,
    result_json         TEXT         NOT NULL,
    llm_provider        VARCHAR(64)  NOT NULL,
    latency_ms          INT          NOT NULL DEFAULT 0,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- AI 微服务切片与向量索引表（生产 pgvector 模式）
CREATE TABLE IF NOT EXISTS policy_chunk (
    chunk_id        VARCHAR(64)  PRIMARY KEY,
    doc_id          BIGINT       NOT NULL,
    doc_code        VARCHAR(64)  NOT NULL,
    doc_title       VARCHAR(200) NOT NULL,
    department      VARCHAR(32)  NOT NULL,
    security_level  INT          NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    chapter         VARCHAR(128) NOT NULL DEFAULT '',
    article_no      VARCHAR(32)  NOT NULL DEFAULT '',
    chunk_index     INT          NOT NULL DEFAULT 0,
    content         TEXT         NOT NULL,
    tokens_json     TEXT         NOT NULL,
    embedding       vector(256)
);

CREATE INDEX IF NOT EXISTS idx_chunk_perm ON policy_chunk (status, security_level, department);
CREATE INDEX IF NOT EXISTS idx_chunk_doc ON policy_chunk (doc_id);
