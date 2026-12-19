# 概要设计、数据库表结构与 API 接口契约文档

- **项目名称**：GovPolicyRAG —— 政企制度合规智能问答与审计平台
- **文档编号**：`GOVRAG-HLD-001`
- **文档版本**：`v1.0`
- **前置基线**：[01-requirements-srs.md](./01-requirements-srs.md)（`GOVRAG-SRS-001 v1.0`）
- **编制日期**：2026-12-19

---

## 1. 系统架构与部署拓扑

### 1.1 双运行模式架构图
系统在代码层面通过**存储与缓存抽象层**，同时兼容**本机零 Docker 演示模式（`local`）**与**生产容器编排模式（`prod`）**，所有本地文件、索引与缓存均严格存放在 `E:\Projects\` 下（Maven 仓库沿用 `D:\java\ali_repo`），零占用 C 盘。

```mermaid
flowchart TD
    subgraph Client["前端展示层 (Port 5173 / Nginx 80)"]
        VUE["frontend-vue<br/>Vue 3 + TypeScript + Element Plus + ECharts"]
    end

    subgraph JavaService["核心业务与安全网关 (Port 8080)"]
        SEC["Spring Security + JWT<br/>RBAC / 部门 / 密级鉴权"]
        RL["RateLimiterService<br/>用户级滑动窗口限流"]
        PII["PiiDesensitizer<br/>输入/输出敏感信息脱敏"]
        DOC["PolicyDocumentService<br/>制度元数据与生命周期管理"]
        QA["QaGatewayService<br/>TraceId 生成 / 权限透传 / 审计落库"]
        EVAL_J["EvalService<br/>评测任务调度与历史持久化"]
    end

    subgraph PythonService["AI & RAG 微服务 (Port 8001, 内网 Token 校验)"]
        CHK["ArticleChunker<br/>政企章/条/款结构化切分"]
        RET["HybridRetriever<br/>Pre-Filtering + BM25 + 向量 + RRF 重排"]
        LLM["LLMProviderFactory<br/>OpenAI 兼容 / Ollama / 离线抽取"]
        EVAL_P["OfflineEvaluator<br/>多策略 Recall@5 / MRR / 越权拦截评测"]
    end

    subgraph Storage["数据与索引层 (Dual-Mode)"]
        DB[("业务库<br/>local: H2 (PG模式)<br/>prod: PostgreSQL 16")]
        CACHE[("缓存/限流<br/>local: 内存缓存<br/>prod: Redis 7")]
        VSTORE[("切片与向量库<br/>local: SQLite + NumPy<br/>prod: PostgreSQL pgvector")]
    end

    VUE -->|"HTTPS / REST + Bearer JWT"| SEC
    SEC --> RL --> PII
    SEC --> DOC
    SEC --> EVAL_J
    PII --> QA
    DOC --> DB
    QA --> DB
    EVAL_J --> DB
    RL --> CACHE
    DOC -->|"X-Internal-Token + X-Trace-Id"| CHK
    QA -->|"X-Internal-Token + 权限上下文"| RET
    EVAL_J -->|"X-Internal-Token"| EVAL_P
    CHK --> VSTORE
    RET --> VSTORE
    RET --> LLM
    EVAL_P --> RET
```

### 1.2 双运行模式配置对照

| 组件能力 | `local` 本地零 Docker 演示模式 | `prod` Docker Compose 生产模式 |
| :--- | :--- | :--- |
| **Java 业务库** | H2 文件库（`MODE=PostgreSQL`，落盘于 `E:\Projects\software-projects\gov-policy-rag\data\runtime\govrag-h2`） | PostgreSQL 16 (`pgvector/pgvector:pg16`) |
| **缓存与限流** | 进程内线程安全滑动窗口缓存（`LocalRateLimiter`） | Redis 7 (`RedisRateLimiter`) |
| **Python 切片/向量库** | SQLite 持久化（`data/runtime/rag_index.db`）+ 内存 BM25 / NumPy 向量检索 | PostgreSQL `pgvector` + BM25 索引 |
| **模型通道** | 支持 `.env` 配置云端 OpenAI 兼容 API、本地 Ollama，或未配置 Key 时自动降级 `local_extractive` | 同左，推荐内网 Ollama 或企业私有网关 |

---

## 2. 工程目录与代码分层蓝图

仓库根目录：`E:\Projects\software-projects\gov-policy-rag`

```text
gov-policy-rag/
├── docs/
│   ├── 01-requirements-srs.md             # M1 需求规格说明书
│   └── 02-architecture-and-db-design.md   # M2 概要、库表与接口设计（本文档）
├── data/
│   ├── sample_policies/                   # 4 份仿真政企规章制度（Markdown）
│   │   ├── 01_travel_expense_public.md
│   │   ├── 02_infosec_dlp_internal.md
│   │   ├── 03_procurement_compliance_internal.md
│   │   └── 04_fund_risk_control_confidential.md
│   └── eval_dataset.json                  # 30 条离线标准评测集（正常/越权/拒答）
├── backend-java/                          # Spring Boot 3.2 (Java 17)
│   ├── pom.xml
│   └── src/main/java/com/govrag/
│       ├── GovPolicyRagApplication.java
│       ├── common/                        # ApiResponse, ErrorCode, BizException, GlobalExceptionHandler, TraceIdFilter
│       ├── config/                        # SecurityConfig, CorsConfig, RestClientConfig, DataInitializer
│       ├── security/                      # JwtTokenProvider, JwtAuthFilter, UserPrincipal, SecurityLevel
│       ├── desensitize/                   # PiiDesensitizer, DesensitizeResult
│       ├── ratelimit/                     # RateLimiterService, LocalRateLimiter
│       ├── client/                        # AiServiceClient (调用 Python 8001)
│       ├── entity/                        # SysUser, PolicyDocument, QaAuditLog, EvalRun
│       ├── mapper/                        # MyBatis-Plus Mapper 接口
│       ├── dto/                           # Request / Response DTO
│       ├── service/                       # AuthService, DocumentService, QaService, AuditService, EvalService
│       └── controller/                    # AuthController, DocumentController, QaController, AuditController, EvalController
├── ai-service-python/                     # FastAPI (Python 3.9+)
│   ├── requirements.txt
│   ├── app/
│   │   ├── main.py                        # FastAPI 入口与生命周期钩子
│   │   ├── core/                          # config.py, security.py (X-Internal-Token 校验)
│   │   ├── schemas/                       # Pydantic 请求/响应模型
│   │   ├── storage/                       # chunk_store.py (SQLite / pgvector 抽象)
│   │   ├── services/
│   │   │   ├── parser.py                  # .md/.txt/.pdf/.docx 文本解析
│   │   │   ├── chunker.py                 # 政企“章/条/款”结构化切分器
│   │   │   ├── embedder.py                # 统一 Embedding（云端 API + 本地确定性中文语义向量）
│   │   │   ├── retriever.py               # Pre-Filtering + BM25 + Vector + RRF 重排
│   │   │   ├── llm_provider.py            # OpenAI 兼容 / Ollama / LocalExtractive 适配器
│   │   │   ├── rag_pipeline.py            # 溯源生成与低置信度拒答编排
│   │   │   └── evaluator.py               # 多策略对比评测引擎
│   │   └── api/routes.py                  # /internal/v1/* 内部接口
│   └── tests/                             # pytest 单元测试（切分/RBAC隔离/混合检索/拒答/评测）
├── frontend-vue/                          # Vue 3 + TS + Vite + Element Plus
│   ├── package.json
│   └── src/
│       ├── api/                           # Axios 封装、JWT 拦截器与业务 API
│       ├── stores/                        # Pinia 用户态（token, userInfo, 角色密级）
│       ├── router/                        # 路由与角色菜单守卫
│       ├── layout/MainLayout.vue          # 政企风格侧边栏 + 顶部密级徽章与账号切换
│       └── views/
│           ├── LoginView.vue              # 登录页 + 3 个演示角色一键登录卡片
│           ├── ChatView.vue               # 合规问答主界面 + 右侧原文条款溯源面板
│           ├── DocumentsView.vue          # 制度知识库上传/授权/启停/切片预览
│           ├── AuditLogsView.vue          # 全链路审计日志查询、统计卡片与 CSV 导出
│           └── EvaluationView.vue         # 离线评测一键运行 + ECharts 多策略对比看板
├── deploy/
│   ├── init-postgres.sql                  # 生产 PostgreSQL + pgvector 初始化 DDL
│   └── nginx.conf                         # 前端静态资源与 /api 反向代理配置
├── scripts/
│   └── start-local.ps1                    # Windows 本地零 Docker 一键启动脚本（全 E 盘缓存）
├── docker-compose.yml                     # 生产级全栈编排
├── .env.example                           # 环境变量配置模板
└── README.md                              # 架构说明、启动手册与简历 STAR 模板
```

---

## 3. 数据库 ER 模型与表结构设计

### 3.1 实体关系图（ER Diagram）

```mermaid
erDiagram
    SYS_USER ||--o{ POLICY_DOCUMENT : "uploads"
    SYS_USER ||--o{ QA_AUDIT_LOG : "asks"
    SYS_USER ||--o{ EVAL_RUN : "triggers"
    POLICY_DOCUMENT ||--o{ POLICY_CHUNK : "splits_into"

    SYS_USER {
        bigint id PK
        varchar username UK
        varchar password_hash
        varchar display_name
        varchar role
        varchar department
        int clearance_level
        boolean enabled
        timestamp created_at
    }

    POLICY_DOCUMENT {
        bigint id PK
        varchar doc_code UK
        varchar title
        varchar department
        int security_level
        varchar version
        date effective_date
        varchar status
        varchar file_name
        varchar file_format
        text content_text
        int chunk_count
        varchar index_status
        bigint uploader_id FK
        timestamp created_at
        timestamp updated_at
    }

    QA_AUDIT_LOG {
        bigint id PK
        varchar trace_id UK
        bigint user_id FK
        varchar username
        varchar department
        int clearance_level
        text question_masked
        boolean desensitized
        varchar desensitize_types
        varchar retrieval_strategy
        varchar hit_doc_ids
        text hit_citations_json
        boolean refused
        varchar refusal_reason
        varchar llm_provider
        int latency_ms
        timestamp created_at
    }

    EVAL_RUN {
        bigint id PK
        varchar run_name
        bigint triggered_by FK
        int dataset_size
        varchar llm_provider
        text summary_json
        text detail_json
        timestamp created_at
    }

    POLICY_CHUNK {
        varchar chunk_id PK
        bigint doc_id FK
        varchar doc_code
        varchar doc_title
        varchar department
        int security_level
        varchar status
        varchar chapter
        varchar article_no
        int chunk_index
        text content
        text tokens_json
        text embedding_json
    }
```

### 3.2 核心业务表字段规格（PostgreSQL / H2 兼容）

#### 1) `sys_user`（系统用户与权限表）
| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK, AUTO_INCREMENT` | 用户主键 |
| `username` | `VARCHAR(64)` | `NOT NULL, UNIQUE` | 登录账号（如 `emp_zhang`） |
| `password_hash` | `VARCHAR(128)` | `NOT NULL` | BCrypt 加密密码 |
| `display_name` | `VARCHAR(64)` | `NOT NULL` | 姓名（如“张明”） |
| `role` | `VARCHAR(32)` | `NOT NULL` | 角色：`EMPLOYEE` / `MANAGER` / `ADMIN` |
| `department` | `VARCHAR(32)` | `NOT NULL` | 所属部门：`RD` / `PROCUREMENT` / `FINANCE` / `INFOSEC` |
| `clearance_level` | `INT` | `NOT NULL` | 密级权限：`1` (`PUBLIC`) / `2` (`INTERNAL`) / `3` (`CONFIDENTIAL`) |
| `enabled` | `BOOLEAN` | `NOT NULL DEFAULT TRUE` | 账号是否启用 |
| `created_at` | `TIMESTAMP` | `NOT NULL` | 创建时间 |

#### 2) `policy_document`（制度文档元数据表）
| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK, AUTO_INCREMENT` | 文档主键 |
| `doc_code` | `VARCHAR(64)` | `NOT NULL, UNIQUE` | 制度编号（如 `GOV-FIN-2026-01`） |
| `title` | `VARCHAR(200)` | `NOT NULL` | 制度全称 |
| `department` | `VARCHAR(32)` | `NOT NULL` | 归属部门：`ALL` / `RD` / `PROCUREMENT` / `FINANCE` / `INFOSEC` |
| `security_level` | `INT` | `NOT NULL` | 密级：`1` / `2` / `3` |
| `version` | `VARCHAR(32)` | `NOT NULL DEFAULT 'v1.0'` | 版本号 |
| `effective_date` | `VARCHAR(20)` | `NULL` | 生效日期（`YYYY-MM-DD`） |
| `status` | `VARCHAR(16)` | `NOT NULL DEFAULT 'ACTIVE'` | 状态：`ACTIVE`（生效） / `INACTIVE`（停用下线） |
| `file_name` | `VARCHAR(255)` | `NOT NULL` | 原始文件名 |
| `file_format` | `VARCHAR(16)` | `NOT NULL` | 文件类型：`md` / `txt` / `pdf` / `docx` |
| `content_text` | `TEXT` | `NOT NULL` | 解析后的完整纯文本（便于重索引与审计核对） |
| `chunk_count` | `INT` | `NOT NULL DEFAULT 0` | 已入库切片总数 |
| `index_status` | `VARCHAR(16)` | `NOT NULL DEFAULT 'PENDING'` | 索引状态：`PENDING` / `INDEXED` / `FAILED` |
| `uploader_id` | `BIGINT` | `NOT NULL` | 上传人用户 ID |
| `created_at` | `TIMESTAMP` | `NOT NULL` | 创建时间 |
| `updated_at` | `TIMESTAMP` | `NOT NULL` | 更新时间 |

- **索引**：`idx_doc_perm (status, security_level, department)`、`uk_doc_code (doc_code)`。

#### 3) `qa_audit_log`（合规问答全链路审计表）
| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK, AUTO_INCREMENT` | 日志主键 |
| `trace_id` | `VARCHAR(64)` | `NOT NULL, UNIQUE` | 全链路追踪 ID（UUID 去横线或 `tr-...`） |
| `user_id` | `BIGINT` | `NOT NULL` | 提问用户 ID |
| `username` | `VARCHAR(64)` | `NOT NULL` | 提问账号快照 |
| `department` | `VARCHAR(32)` | `NOT NULL` | 提问时所属部门快照 |
| `clearance_level` | `INT` | `NOT NULL` | 提问时密级快照 |
| `question_masked` | `TEXT` | `NOT NULL` | **脱敏后**的问题文本（绝不落明文 PII） |
| `desensitized` | `BOOLEAN` | `NOT NULL DEFAULT FALSE` | 是否触发脱敏 |
| `desensitize_types` | `VARCHAR(128)` | `NULL` | 命中的敏感类型（逗号分隔，如 `PHONE,ID_CARD`） |
| `retrieval_strategy` | `VARCHAR(32)` | `NOT NULL` | 检索策略：`hybrid_rerank` / `vector_only` / `bm25_only` |
| `hit_doc_ids` | `VARCHAR(255)` | `NULL` | 命中文档 ID 列表（逗号分隔） |
| `hit_citations_json` | `TEXT` | `NULL` | 命中的引用条款摘要 JSON |
| `refused` | `BOOLEAN` | `NOT NULL DEFAULT FALSE` | 是否触发合规拒答 |
| `refusal_reason` | `VARCHAR(255)` | `NULL` | 拒答原因（如 `NO_AUTHORIZED_CHUNKS` / `LOW_CONFIDENCE`） |
| `llm_provider` | `VARCHAR(32)` | `NOT NULL` | 实际执行通道：`openai_compat` / `ollama` / `local_extractive` |
| `latency_ms` | `INT` | `NOT NULL` | 端到端响应耗时（毫秒） |
| `created_at` | `TIMESTAMP` | `NOT NULL` | 提问时间 |

- **索引**：`idx_audit_created (created_at DESC)`、`idx_audit_user (user_id, created_at DESC)`、`idx_audit_refused (refused)`。

#### 4) `eval_run`（离线评测记录表）
| 字段名 | 类型 | 约束 | 说明 |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | `PK, AUTO_INCREMENT` | 评测批次主键 |
| `run_name` | `VARCHAR(128)` | `NOT NULL` | 批次名称（如“基线对比评测 2026-12-19”） |
| `triggered_by` | `BIGINT` | `NOT NULL` | 发起管理员 ID |
| `dataset_size` | `INT` | `NOT NULL` | 评测用例条数（默认 30） |
| `llm_provider` | `VARCHAR(32)` | `NOT NULL` | 评测所用通道 |
| `summary_json` | `TEXT` | `NOT NULL` | 三种策略汇总指标 JSON（Recall@5 / MRR@5 / CitationAcc / RbacBlockRate / RefusalAcc / P95Ms） |
| `detail_json` | `TEXT` | `NOT NULL` | 逐条评测明细 JSON |
| `created_at` | `TIMESTAMP` | `NOT NULL` | 运行时间 |

---

## 4. 关键核心机制详细设计

### 4.1 政企公文条款级切分器（`ArticleChunker`）
1. **层级识别**：逐行扫描识别章节标题（`^#*\s*第[一二三四五六七八九十百千0-9]+章.*`）与条款起始（`^(\*\*|\s)*第[一二三四五六七八九十百千0-9]+条`）。
2. **元数据注入**：每个切片绑定 `{ doc_id, doc_code, doc_title, department, security_level, status, chapter, article_no, chunk_index }`。
3. **超长条款保护**：单个条款长度若超过 `600` 字符，则按句号/分号/换行拆分，保留 `60` 字符滑动重叠（overlap），并沿用同一 `article_no`。
4. **兜底策略**：对非“章/条”结构的普通说明文档，回退为按段落聚合切分（目标 `450` 字符，重叠 `60` 字符）。

### 4.2 Pre-Filtering 混合检索与 RRF 重排管线
1. **刚性前置过滤（Pre-Filtering）**：
   先从索引库按以下 SQL 条件筛选允许候选切片集合 $\mathcal{C}_{\text{auth}}$：
   ```sql
   SELECT * FROM policy_chunk
   WHERE status = 'ACTIVE'
     AND security_level <= :clearance_level
     AND (:role = 'ADMIN' OR department = 'ALL' OR department = :department);
   ```
   若 $\mathcal{C}_{\text{auth}} = \emptyset$，直接返回拒答 `NO_AUTHORIZED_CHUNKS`。
2. **双路召回**：
   - **BM25 词法路**：对切片内容与标题执行中文分词（`jieba` + 保留阿拉伯数字/英文编号/“第X条”完整 token），计算 BM25 分值与词法排名 $r_{\text{bm25}}(c)$。
   - **向量语义路**：使用统一 `BaseEmbedder`（支持 OpenAI/Ollama Embedding 接口；无外部向量接口时自动采用**确定性本地中文 2-gram/3-gram + 词级哈希投影归一化向量**，零外网、零 C 盘模型下载且能稳定捕捉中文语义重合），计算余弦相似度与语义排名 $r_{\text{vec}}(c)$。
3. **RRF 融合与特征重排（`hybrid_rerank`）**：
   - 倒数排名融合分值：
     $$\text{score}_{\text{rrf}}(c) = \frac{0.55}{60 + r_{\text{bm25}}(c)} + \frac{0.45}{60 + r_{\text{vec}}(c)}$$
   - **特征重排加权**：若用户问题中显式出现该切片的条款号（如“第八条”）或核心制度关键词命中标题，给予额外相关性加成，并映射到可解释置信度 `confidence_score ∈ [0, 1]`。
4. **合规拒答阈值校验**：
   - 若 Top-1 切片综合置信度 `< REFUSAL_THRESHOLD`（默认 `0.28`，可通过环境变量调优），则强制判定 `refused = true`、`refusal_reason = "LOW_CONFIDENCE"`，**不调用大模型编造回答**。

### 4.3 PII 敏感信息脱敏规则（Java `PiiDesensitizer`）

| 敏感类型 | 匹配特征 | 脱敏替换结果示例 |
| :--- | :--- | :--- |
| `ID_CARD` | 18 位中国大陆居民身份证号 | `440************123X` |
| `BANK_CARD` | 16–19 位纯数字银行卡号 | `6222***********8890` |
| `PHONE` | 11 位中国大陆手机号（`1[3-9]\d{9}`） | `138****5678` |
| `EMAIL` | 标准电子邮箱 | `z***@company.com` |
| `EMP_NO` | 企业工号格式（如 `EMP20260088` / `GH-88421`） | `EMP****88` |

> **处理顺序**：严格按“身份证 → 银行卡 → 手机号 → 邮箱 → 工号”顺序匹配，防止 18 位身份证号或银行卡号被 11 位手机号正则误截取。

### 4.4 统一 LLM 适配器与降级策略
- **`openai_compat`**：通过标准 `POST {LLM_BASE_URL}/chat/completions` 调用 DeepSeek、通义千问、Gemini OpenAI 兼容端点。
- **`ollama`**：通过 `POST {OLLAMA_BASE_URL}/api/chat` 调用本地私有化开源模型（如 `qwen2.5:7b`），满足内网数据不出域。
- **`local_extractive`**：零外部依赖确定性模式——严格从 Top-K 命中原文切片提取关键条款句子、按要点编排回答并绑定原文引用。当 `LLM_PROVIDER=openai_compat` 但未配置 `LLM_API_KEY` 或网络异常时，自动降级至此模式并标记 `fallback=true`，确保项目随时可稳定演示。

---

## 5. API 接口契约规范

### 5.1 统一响应结构与错误码
所有对外接口（`/api/v1/**`）统一返回 JSON：
```json
{
  "code": 200,
  "message": "OK",
  "data": {},
  "traceId": "tr-9f4e2a1b8c7d4e6f",
  "timestamp": "2026-12-19T22:18:00+08:00"
}
```

| 业务码 `code` | HTTP 状态 | 含义 |
| :---: | :---: | :--- |
| `200` | `200` | 请求成功 |
| `40001` | `400` | 请求参数校验失败 |
| `40101` | `401` | 未登录或 JWT 已过期/无效 |
| `40301` | `403` | 角色或密级权限不足 |
| `40401` | `404` | 资源不存在 |
| `42901` | `429` | 触发用户频率限流 |
| `50001` | `500` | 服务内部异常 |
| `50301` | `503` | 下游 AI 服务不可用 |

### 5.2 对外 REST API 清单（`backend-java`, Port `8080`）

#### A. 认证与角色模块
- `GET /api/v1/auth/demo-accounts`（免登录）：返回 3 个演示账号的用户名、姓名、部门、密级说明（不返回密码明文；前端提示统一演示密码 `GovRag@2026`）。
- `POST /api/v1/auth/login`（免登录）：
  - Request: `{ "username": "emp_zhang", "password": "GovRag@2026" }`
  - Response `data`: `{ "token": "eyJ...", "expiresIn": 86400, "user": { "id": 1, "username": "emp_zhang", "displayName": "张明", "role": "EMPLOYEE", "department": "RD", "clearanceLevel": 1, "clearanceLabel": "公开" } }`
- `GET /api/v1/auth/me`（需登录）：返回当前用户权限画像。

#### B. 制度文档管理模块
- `GET /api/v1/documents`（需登录）：按当前用户可见权限分页查询制度列表（支持 `keyword`、`department`、`securityLevel`、`status` 筛选；`ADMIN` 可见全部）。
- `POST /api/v1/documents`（限 `MANAGER` / `ADMIN`）：上传 `.md/.txt/.pdf/.docx` 文件（`multipart/form-data`）或提交制度文本，持久化并同步触发 Python 建索引。
  - 校验：`MANAGER` 仅允许上传本部门且密级 ≤ 自身密级的文档；`ADMIN` 可上传任意部门与密级。
- `GET /api/v1/documents/{id}/chunks`（需登录且具备该文档权限）：查看条款切片列表预览。
- `PATCH /api/v1/documents/{id}/status`（限 `ADMIN` 或同部门 `MANAGER`）：切换 `ACTIVE` / `INACTIVE`，并同步更新 AI 切片状态。
- `DELETE /api/v1/documents/{id}`（限 `ADMIN`）：删除文档记录并级联清除 AI 切片索引。

#### C. 合规智能问答模块（核心）
- `POST /api/v1/qa/ask`（需登录，受限流保护）
  - Request:
    ```json
    {
      "question": "我手机号13812345678，请问出差去深圳住宿标准最高多少？",
      "strategy": "hybrid_rerank",
      "topK": 5
    }
    ```
    （`strategy` 可选值：`hybrid_rerank`（默认）、`vector_only`、`bm25_only`；非 `ADMIN` 固定使用 `hybrid_rerank` 或允许体验对比）
  - Response `data`:
    ```json
    {
      "traceId": "tr-9f4e2a1b8c7d4e6f",
      "answer": "根据《员工差旅费与日常报销管理办法（2026修订版）》第六条规定，一线城市（含深圳）普通员工住宿费上限为 500 元/人·天……",
      "refused": false,
      "refusalReason": null,
      "desensitized": true,
      "desensitizeTypes": ["PHONE"],
      "questionMasked": "我手机号138****5678，请问出差去深圳住宿标准最高多少？",
      "retrievalStrategy": "hybrid_rerank",
      "llmProvider": "local_extractive",
      "latencyMs": 142,
      "citations": [
        {
          "chunkId": "doc1_c04",
          "docId": 1,
          "docCode": "GOV-ADM-2026-01",
          "docTitle": "员工差旅费与日常报销管理办法（2026修订版）",
          "department": "ALL",
          "securityLevel": 1,
          "chapter": "第二章 差旅费报销标准",
          "articleNo": "第六条",
          "snippet": "第六条 住宿费实行分地区、分职级限额标准：一线城市（北京、上海、广州、深圳）普通员工不超过500元/人·天……",
          "score": 0.91
        }
      ]
    }
    ```

#### D. 安全审计日志模块（限 `ADMIN`）
- `GET /api/v1/audit/logs`：支持 `page`, `size`, `username`, `refused`, `desensitized`, `keyword`, `startTime`, `endTime` 分页查询。
- `GET /api/v1/audit/stats`：返回总提问量、今日提问量、触发脱敏次数、拒答/越权拦截次数、平均耗时、热门命中制度统计。
- `GET /api/v1/audit/logs/export`：导出 UTF-8 BOM CSV 文件（Excel 打开中文不乱码）。

#### E. 离线评测看板模块（限 `ADMIN`）
- `POST /api/v1/eval/run`：触发 Python 对内置 30 条评测集并行/依次跑完 `vector_only`、`bm25_only`、`hybrid_rerank` 三种策略，将结果落库 `eval_run` 并返回。
- `GET /api/v1/eval/runs`：获取历史评测批次摘要列表。
- `GET /api/v1/eval/runs/{id}`：获取单次评测的完整汇总指标与 30 条明细。

---

### 5.3 对内微服务 API 清单（`ai-service-python`, Port `8001`）
所有 `/internal/v1/**` 接口必须在 Header 携带：
- `X-Internal-Token: <shared-secret>`（缺失或不匹配返回 `401`）
- `X-Trace-Id: <traceId>`（透传至 Python 结构化日志）

| 方法与路径 | 用途 | 关键入参 / 出参 |
| :--- | :--- | :--- |
| `GET /internal/v1/health` | 健康检查与当前模型/索引状态 | 返回 `status`, `chunkCount`, `llmProvider`, `storageBackend` |
| `POST /internal/v1/index/upsert` | 解析/切分文档并构建 BM25 + 向量索引 | 入参含文档元数据与正文（或 base64 文件）；返回 `chunkCount`, `chunksPreview` |
| `POST /internal/v1/index/status` | 同步文档 `ACTIVE` / `INACTIVE` 状态 | `{ "doc_id": 1, "status": "INACTIVE" }` |
| `DELETE /internal/v1/index/{doc_id}` | 删除指定文档全部切片 | 返回 `deletedChunks` |
| `GET /internal/v1/index/{doc_id}/chunks` | 查询文档切片详情列表 | 返回切片数组（含 `chapter`, `article_no`, `content`） |
| `POST /internal/v1/rag/query` | 执行 Pre-Filtering 混合检索 + 溯源生成 | 入参强制要求 `auth_context: { user_id, role, department, clearance_level }` + `question` + `strategy` + `top_k` |
| `POST /internal/v1/eval/run` | 运行 30 条评测集多策略对比 | 返回 `strategies: { vector_only, bm25_only, hybrid_rerank }` 指标及逐条结果 |

---

## 6. 环境变量配置基线（`.env.example`）

```env
# === 内部服务鉴权 ===
INTERNAL_API_TOKEN=govrag-internal-secret-change-me
JWT_SECRET=govrag-jwt-secret-key-must-be-at-least-32-bytes-long

# === 运行模式 (local / prod) ===
SPRING_PROFILES_ACTIVE=local
AI_SERVICE_URL=http://127.0.0.1:8001

# === 生产数据库与 Redis (prod 模式使用) ===
POSTGRES_HOST=127.0.0.1
POSTGRES_PORT=5432
POSTGRES_DB=govrag
POSTGRES_USER=govrag
POSTGRES_PASSWORD=govrag_change_me
REDIS_HOST=127.0.0.1
REDIS_PORT=6379

# === 统一 LLM 适配器 ===
# 可选: openai_compat | ollama | local_extractive
LLM_PROVIDER=openai_compat
LLM_BASE_URL=https://api.deepseek.com/v1
LLM_API_KEY=
LLM_MODEL=deepseek-chat
OLLAMA_BASE_URL=http://127.0.0.1:11434
OLLAMA_MODEL=qwen2.5:7b

# === 检索与拒答阈值 ===
REFUSAL_THRESHOLD=0.28

# === 本地缓存与数据目录 (严格 E 盘) ===
PIP_CACHE_DIR=E:\Projects\.cache\pip
npm_config_cache=E:\Projects\.cache\npm
HF_HOME=E:\Projects\.cache\hf
TEMP=E:\Projects\.cache\tmp
TMP=E:\Projects\.cache\tmp
```

---

## 7. M2 评审确认项
本设计文档评审通过后，即进入 **M3（分模块编码实现与单元测试）**，推进顺序为：
1. **M3-1**：初始化工程结构、`.env.example`、4 份仿真政企制度文档 + 30 条标准评测集；
2. **M3-2**：开发并自测 `ai-service-python`（`pytest` 全通过）；
3. **M3-3**：开发并自测 `backend-java`（`mvn test` 全通过）；
4. **M3-4**：开发并构建 `frontend-vue`（`npm run build` 通过），随后进入 M4 全栈联调验收、Docker 编排与简历包装。
