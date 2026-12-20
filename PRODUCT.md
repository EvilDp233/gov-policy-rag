# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

- **Primary Users**: Employees, procurement/business managers, and compliance/finance risk administrators inside Chinese State-Owned Enterprises (央国企), financial institutions, and large organizations.
- **Situation & Job**: Rapidly querying internal red-header regulations (travel reimbursement, procurement bidding, information security, major fund disbursement) with verifiable article citations, auditing draft procurement/service contracts against red-line policies before signing, and governing RBAC data boundaries, PII desensitization, Token FinOps costs, and audit trails.

## Product Purpose

**GovPolicyRAG（政企制度合规智能问答与安全审计平台）** provides an intranet-ready, zero-hallucination compliance Q&A and contract risk-review console. Success means users find exact policy clauses with full-text highlighting in seconds, unauthorized cross-clearance retrieval is blocked at the database layer with 0% leakage, high-risk contract clauses are caught deterministically before signing, and every query carries an exportable TraceId audit trail.

## Positioning

Unlike generic chatbot wrappers that filter answers via prompt engineering, GovPolicyRAG enforces **database-layer Pre-Filtering RBAC** (Role × Department × 3-Tier Security Clearance), pairs **dual-channel SSE streaming (reasoning + content)** with **permission-scoped O(1)-invalidated caching**, and combines a **deterministic compliance rule engine (RULE-01~08)** with **RBAC-filtered RAG semantic review**.

## Operating Context

- Desktop enterprise intranet browsers (`1280px` – `1920px+`) in daytime office lighting, used alongside policy PDFs, contract drafts, and audit Excel spreadsheets.
- Dual-service architecture: Spring Boot 3.2 security gateway (`:8080`) + FastAPI RAG/review engine (`:8001`) + Vue 3 / TypeScript / Element Plus / ECharts frontend (`:5173`).
- Offline-capable local deployment (H2 + SQLite) and Docker production deployment (PostgreSQL pgvector + Redis + Nginx); must render crisply without depending on blocked external font CDNs.

## Capabilities and Constraints

- **Confirmed Modules**: Login with 3 demo clearance accounts (`emp_zhang` PUBLIC, `mgr_li` INTERNAL, `fin_admin` CONFIDENTIAL), Compliance Dashboard (KPIs, 7-day trend, clearance distribution, FinOps cache strip), Multi-Session Streaming Q&A (SSE reasoning/content, 4-tier thinking budget, full-text policy reader drawer, RLHF feedback), Dual-Engine Contract & Procurement Compliance Review (file upload, sample contracts, HTML report export), Policy Knowledge Base, RBAC Permission Matrix, Audit Logs & CSV Export, 30-Case Offline Evaluation, and AI/Safety Hot-Config Settings.
- **Technical Constraints**: Preserve all existing Vue routes, Pinia auth store, Axios/SSE API contracts, Element Plus component interactivity, and zero-external-CDN offline reliability.

## Brand Commitments

- **Product Name**: GovPolicyRAG · 政企制度合规智能问答与安全审计平台 (v3.0).
- **Voice**: Authoritative, precise, institutional, audit-ready, calm — never playful, cartoonish, or generic SaaS flashy.

## Evidence on Hand

- Real 30-case benchmark results in `data/eval_dataset.json`: `hybrid_rerank` achieves Recall@5 = 100.0%, MRR@5 = 1.0000, Top-1 Citation Accuracy = 100.0%, RBAC Block Rate = 100.0%, Refusal Accuracy = 100.0%, P95 Retrieval Latency = 11.0 ms (vs `vector_only` 65.0%).
- Live DeepSeek streaming + RBAC cache benchmark: Cache hit latency 3 ms (0 tokens consumed) vs live inference 3.6 s.

## Product Principles

1. **Authority through precision, not decoration**: Visual polish must reinforce institutional trust and scanability.
2. **Security state is always unmistakable**: Clearance level (`PUBLIC` / `INTERNAL` / `CONFIDENTIAL`), PII masking, RBAC blocks, and cache hits must read at a glance via semantic color + shape + label.
3. **Zero broken workflows**: Every control, filter, modal, drawer, SSE stream, and export stays fast, keyboard-accessible, and predictable.
4. **Offline-first craft**: Typography, custom SVG icons, and surface tokens must render with zero reliance on external CDNs.

## Accessibility & Inclusion

- WCAG AA contrast (≥4.5:1 body text, ≥3:1 large text and interactive controls).
- Visible `:focus-visible` keyboard rings, tabular numerals for all metrics/tables, and non-color indicators alongside every status color.
