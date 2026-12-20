# GovPolicyRAG —— 政企制度合规智能问答与安全审计平台

> 面向央国企、国有大行及大型组织内网合规场景的企业级 RAG 与风控平台：采用 **Java (Spring Boot 3.2) 核心安全网关 + Python (FastAPI) AI 检索与审查引擎 + Vue 3 多主题控制台**解耦架构，完整落地 **数据库层 Pre-Filtering 三级密级权限隔离、条款级混合检索与原文高亮溯源、五类 PII 双端脱敏、双通道 SSE 流式推送、RBAC 权限域 O(1) 隔离缓存、双引擎合同合规审查、TraceId 全链路审计与 30 条基准集自动化评测**。

---

## 1. 系统架构

```mermaid
flowchart LR
    U["Vue 3 + TypeScript + Element Plus + ECharts<br/>三主题切换 (浅色 / 护眼深色 / 绘本)<br/>(Port 5173 / Nginx 8088)"] -->|"REST + Bearer JWT + fetch SSE"| J["backend-java<br/>Spring Boot 3.2 (Port 8080)"]
    subgraph JavaCore["Java 业务与安全网关"]
        J1["JWT + RBAC 三级密级鉴权 + 权限矩阵"]
        J2["PII 五类敏感信息双端脱敏 (严序防误截)"]
        J3["PermissionScopedQaCache (O(1) 失效零越权)"]
        J4["滑动窗口限流 + SseEmitter 透传 + TraceId 审计"]
    end
    J --- JavaCore
    J -->|"X-Internal-Token + 权限上下文 + X-Trace-Id"| P["ai-service-python<br/>FastAPI (Port 8001)"]
    subgraph PythonAI["Python AI & 合规审查微服务"]
        P1["章/条/款结构化切分 + 意图路由与指代消解"]
        P2["SQL Pre-Filtering 混合检索<br/>BM25 + 向量 + RRF 条款特征重排"]
        P3["双引擎合同合规审查 (RULE-01~08 + RAG 语义)"]
        P4["30 条自建基准集多策略自动化评测"]
    end
    P --- PythonAI
    P -->|"统一模型适配器 + 4 档思考预算"| LLM["云端 OpenAI 兼容 API (DeepSeek 等)<br/>/ 本地 Ollama 私有化 (数据不出域)<br/>/ 离线原文溯源降级"]
```

---

## 2. 核心工程亮点（v3.0 企业级完整版）

1. **文档级 RBAC 前置权限隔离（Pre-Filtering）与实时权限矩阵**
   - 制度按部门（`ALL` / `PROCUREMENT` / `FINANCE` / `RD` / `INFOSEC`）与三级密级（`1-公开` / `2-内部` / `3-机密`）受控管理。
   - Java 网关校验 JWT 后透传不可伪造的权限上下文至 Python 服务，**在数据库 SQL 查询层直接硬过滤切片**（配套联合索引 `idx_chunk_perm`），绝不“先召回再靠提示词拦截”，从根源免疫越权 Prompt 注入。
   - 内置 **RBAC 用户与权限矩阵管理中心**：支持在线新增/编辑用户角色、部门与密级，实时可视化“用户 × 制度”访问边界。
2. **全链路 SSE 双通道流式输出 + 4 档思考 FinOps 成本治理**
   - 完整打通 `FastAPI StreamingResponse -> Spring Boot SseEmitter (无缓冲转发) -> Vue 3 fetch ReadableStream` 全链路流式推送，实时分流 `reasoning_delta`（深度思考过程）与 `content_delta`（合规正文），支持通过 `AbortController` 随时中止生成。
   - 支持 **关闭 / 低 / 中 / 高** 四档思考预算控制，实时核算并审计每条问答的 `promptTokens`、`reasoningTokens` 与预估费用（CNY）。
3. **双引擎合同与采购方案合规审查（确定性红线 + RAG 语义深审）**
   - 内置 **合同与采购合规审查中心**（支持 `.txt` / `.md` / `.pdf` / `.docx` 上传与示例一键填充）：
     - **引擎 A · 规则硬引擎（`RULE-01`~`RULE-08`）**：纯代码毫秒级拦截“≥50 万未公开招标”“履约保证金超 10%”“个人账户/现金/白条收付”“化整为零拆单”“≥30 万缺采购/法务/财务三方联合会签”“≥500 万三重一大党委会/董事会审批预警”“公网大模型/明文传输等 DLP 红线”“验收/违约/保密必备条款缺失”，并按当前用户密级动态裁剪引用制度标题；
     - **引擎 B · RBAC-RAG 语义深审**：结合授权制度条文输出结构化风险清单与修订建议，全链路 PII 脱敏落库，支持**一键导出带水印 HTML 审查报告**。
4. **RBAC 权限隔离缓存（零越权串缓存）与慢查询可观测性**
   - 设计 `PermissionScopedQaCache`（`ConcurrentHashMap` + `AtomicLong`），缓存键强制绑定 `v{corpusVersion}:{role}:{department}:{clearanceLevel}:{strategy}:{qaMode}:{thinkingLevel}:{normalizedQuestion}`，限定仅首轮无 PII 请求入池，实现高频问答 **`~3 ms / 0 Token` 秒回**（对比实时推理 `~3.6 s`）且不同密级/部门绝对不串缓存。
   - 制度新增/停用/删除或模型配置热更新时原子递增 `corpusVersion` 实现 **O(1) 全局瞬间失效**；合规总览与审计日志联动展示缓存命中率、累计省流 Token、节约成本与慢查询（`≥3500 ms`）告警。
5. **条款级混合检索 + 多轮指代消解 + PII 双端脱敏与 RLHF 闭环**
   - 针对红头文件按“第 X 章 / 第 X 条”完整切分，融合 BM25 与向量检索（加权 RRF + 显式条款号/标题特征重排）+ 饱和函数可解释置信度低阈值强制拒答；
   - 严格按 `身份证 -> 银行卡 -> 手机号 -> 邮箱 -> 企业工号` 顺序双端掩码脱敏（避免长号码被手机号正则误截），支持原文抽屉高亮溯源与逐条 👍/👎 反馈沉淀至审计库。
6. **三套 Web 主题无缝切换与响应式图表联动**
   - 顶栏与登录页内置 **浅色（默认素雅办公）/ 护眼深色（低眩光原生暗色）/ 绘本（暖彩手账）** 三套主题一键切换（Pinia + `localStorage` 零闪烁持久化），同步联动 Element Plus 原生暗色变量与 ECharts 看板自动重绘，兼顾窄屏分屏自适应与 WCAG AA 可读性。

---

## 3. 自动化离线评测实测结果（30 条自建基准测试集）

内置 [`data/eval_dataset.json`](data/eval_dataset.json)（20 条正常合规检索 + 5 条跨密级越权测试 + 5 条制度外拒答测试），本机实测多策略对比结果如下：

| 检索策略 | Recall@5 | MRR@5 | Top-1 引用准确率 | RBAC 越权拦截率 | 无依据拒答准确率 | P95 检索耗时 |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `vector_only`（纯向量） | 65.0% | 0.6500 | 65.0% | 100.0% | 100.0% | 7.6 ms |
| `bm25_only`（纯 BM25） | 100.0% | 1.0000 | 100.0% | 80.0% | 80.0% | 7.0 ms |
| **`hybrid_rerank`（混合检索 + 重排）** | **100.0%** | **1.0000** | **100.0%** | **100.0%** | **100.0%** | **11.0 ms** |

> 结论：纯向量对精确金额/条款号召回偏弱，纯 BM25 在低相关越权/库外问题上存在泛词误触发；混合检索 + RRF 条款特征重排在 **11.0 ms P95 耗时**下同时实现 **100% 召回、100% Top-1 引用准确与 100% 越权/拒答防护**。

---

## 4. 适用场景与对口岗位

| 适用业务场景 | 对口投递岗位 | 重点突出模块 |
| :--- | :--- | :--- |
| 央国企内网制度与公文智能问答 | **Java 后端开发工程师**（央国企信息中心 / 银行软开） | Spring Boot 3 安全网关、JWT/RBAC、权限隔离缓存 O(1) 失效、滑动窗口限流、`SseEmitter` 透传与 TraceId 审计 |
| 国企招投标与合同签前合规风控 | **AI 应用研发 / 大模型工程岗**（央企数科 / 研究院） | Pre-Filtering 安全 RAG、条款切分与混合重排、`RULE-01~08` + RAG 双引擎合同审查、FinOps 与量化评测 |
| 金融/政务数字化中后台建设 | **软件研发 / 全栈开发工程师** | GB/T 8567 需求与架构设计文档、Java + Python + Vue 3 全栈交付、三主题响应式交互与 Docker 编排 |
| 银行/保险/涉密内网安全合规 | **信息安全 / 合规风控研发岗** | 三级密级前置隔离、五类 PII 双端脱敏、DLP 红线检测、本地 Ollama 私有化（数据不出域）与审计导出 |

---

## 5. 项目文档与校招求职资料包（`docs/`）

本仓库已完整沉淀**规范软件工程文档**与**面试/简历实战资料包**，可直接查阅：

| 文档路径 | 内容定位 |
| :--- | :--- |
| [`docs/01-requirements-srs.md`](docs/01-requirements-srs.md) | 需求规格说明书（参照 GB/T 8567 / IEEE 830） |
| [`docs/02-architecture-and-db-design.md`](docs/02-architecture-and-db-design.md) | 系统概要设计、ER 库表设计与前后端 API 契约 |
| [`docs/03-interview-qa-and-defense.md`](docs/03-interview-qa-and-defense.md) | **面试高频拷打题库与答辩手册**：电梯演讲、白板架构/时序图、18 道真实源码级面试深挖题、模拟面试官自测清单与考前速查卡 |
| [`docs/04-resume-and-role-guide.md`](docs/04-resume-and-role-guide.md) | **简历撰写指南与岗位投递攻略**：Java 后端 / AI 工程 / 综合全栈 / 安全合规 4 套专属 STAR 简历模板 + 面试现场 3 分钟实机演示脚本 |
| [`DESIGN.md`](DESIGN.md) / [`PRODUCT.md`](PRODUCT.md) | 前端设计系统规范（含三套切换主题 Token 定义）与产品定位文档 |

---

## 6. 快速启动与自动化测试

### 6.1 预置演示账号（密码统一：`GovRag@2026`）

| 账号 | 角色 | 部门 | 密级 | 权限演示效果 |
| :--- | :--- | :--- | :---: | :--- |
| `emp_zhang` | 普通员工 | 研发部 | 公开 (1) | 仅查公开差旅制度；问 500 万资金审批或招投标细则将被强制拦截拒答 |
| `mgr_li` | 部门经理 | 采购部 | 内部 (2) | 可查公开 + 信息安全 + 采购细则；问财务机密细则仍被拦截 |
| `fin_admin` | 风控管理员 | 财务部 | 机密 (3) | 全部制度可见 + 文档全生命周期管理 + RBAC 权限矩阵 + 审计日志与离线评测看板 |

### 6.2 方式一：Windows 零 Docker 本地一键启动（推荐开发与面试演示）
1. 复制 `.env.example` 为 `.env`（可选填写 `LLM_API_KEY` 接入 DeepSeek/通义/Gemini 或配置本地 Ollama；留空即可直接以离线原文溯源模式完整演示）。
2. 在 PowerShell 运行一键脚本：
   ```powershell
   .\scripts\start-local.ps1
   ```
3. 访问地址：
   - 前端控制台：`http://localhost:5173`
   - 后端 Swagger 文档：`http://localhost:8080/swagger-ui.html`
   - Python AI 健康检查：`http://127.0.0.1:8001/internal/v1/health`

### 6.3 方式二：Docker Compose 生产级部署（PostgreSQL pgvector + Redis + Nginx）
```bash
cp .env.example .env
docker compose up -d --build
# 部署后访问 http://localhost:8088
```

### 6.4 自动化测试与构建验证
```powershell
# 1. Python AI 引擎单元测试（8/8 PASS）
cd ai-service-python && .\.venv\Scripts\python.exe -m pytest -v

# 2. Java 业务网关单元测试（4/4 PASS，含跨密级缓存隔离与版本号失效测试）
cd backend-java && mvn test

# 3. Vue 3 前端类型检查与生产构建
cd frontend-vue && npm run build
```

---

## 7. 央国企 IT/科技岗简历速览模板（完整分岗位 4 版本见 [`docs/04-resume-and-role-guide.md`](docs/04-resume-and-role-guide.md)）

> **项目名称**：GovPolicyRAG —— 政企制度合规智能问答与安全审计平台（独立全栈研发）
> **技术栈**：Java 17、Spring Boot 3.2、Spring Security + JWT、MyBatis-Plus、PostgreSQL (pgvector)、Redis、Python FastAPI、Vue 3 + TypeScript + Element Plus + ECharts、Docker Compose
>
> - **系统架构解耦**：针对政企内网大模型落地的安全与合规痛点，设计“Java 核心业务与安全网关 + Python AI 检索引擎”双服务架构，内部通过 `X-Internal-Token` 与 `TraceId` 实现不可伪造权限透传与全链路审计；支持零依赖本地演示与 Docker 生产编排双模式部署。
> - **数据安全与合规治理**：实现基于“角色 × 部门 × 三级密级”的数据库层 **Pre-Filtering 前置权限过滤**与可视化权限矩阵（免疫越权 Prompt 注入）；研发严序五类 PII 双端脱敏器（身份证/银行卡/手机号/邮箱/工号）与用户级滑动窗口限流，配套全链路审计查询与 CSV 导出。
> - **RAG 精度优化与双引擎合同审查**：针对红头文件按“章/条/款”结构化切分，融合 BM25 与向量检索（加权 RRF + 条款特征重排）及低置信拒答防幻觉；构建“8 条确定性合规红线规则 + RBAC-RAG 大模型语义深审”双引擎合同审查模块，支持多格式文档上传与带水印 HTML 报告导出。
> - **流式交互、安全缓存与 FinOps 治理**：打通 `FastAPI -> Spring Boot SseEmitter -> Vue 3` 双通道 SSE 流式推送与 4 档思考预算治理；设计 `PermissionScopedQaCache` 权限域隔离缓存（语料版本号 O(1) 全局失效、仅首轮无 PII 请求入池），实现高频问题 `~3 ms / 0 Token` 秒回与零越权串缓存，联动浅色/深色/绘本三主题前端与慢查询（≥3.5s）告警。
> - **量化评测与工程质量**：基于 30 条自建基准测试集（正常检索/跨密级越权/库外拒答）与 ECharts 看板对比验证，混合重排将 **Recall@5 与 Top-1 引用准确率由 `65.0%` 提升至 `100.0%`**，**RBAC 越权拦截率与无依据拒答率均达 `100.0%`**，P95 检索耗时 **`11.0 ms`**。
