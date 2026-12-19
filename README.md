# GovPolicyRAG —— 政企制度合规智能问答与安全审计平台

> 面向央国企、金融机构及大型组织内网合规场景的企业级 RAG 系统：采用 **Java (Spring Boot 3) 核心安全网关 + Python (FastAPI) AI 检索引擎 + Vue 3 控制台**解耦架构，完整落地 **RBAC 前置权限隔离、条款级混合检索与原文溯源、PII 双端脱敏、TraceId 全链路审计与自动化离线评测**。

---

## 1. 系统架构

```mermaid
flowchart LR
    U["Vue 3 + Element Plus + ECharts<br/>(Port 5173 / Nginx 8088)"] -->|"REST + Bearer JWT"| J["backend-java<br/>Spring Boot 3.2 (Port 8080)"]
    subgraph JavaCore["Java 业务与安全网关"]
        J1["JWT + RBAC 三级密级鉴权"]
        J2["PII 五类敏感信息双端脱敏"]
        J3["滑动窗口限流 + TraceId 审计"]
        J4["制度文档元数据与生命周期"]
    end
    J --- JavaCore
    J -->|"X-Internal-Token + 权限上下文"| P["ai-service-python<br/>FastAPI (Port 8001)"]
    subgraph PythonAI["Python AI & RAG 微服务"]
        P1["章/条/款结构化切分器"]
        P2["Pre-Filtering 混合检索<br/>BM25 + 向量 + RRF 重排"]
        P3["原文溯源绑定 + 低置信拒答"]
        P4["30 条标准集离线对比评测"]
    end
    P --- PythonAI
    P -->|"统一 BaseLLMProvider"| LLM["云端 OpenAI 兼容 API<br/>/ 本地 Ollama 私有化<br/>/ 离线原文溯源降级"]
```

---

## 2. 核心工程亮点（v2.0 企业级完整版）

1. **文档级 RBAC 前置权限隔离（Pre-Filtering）与实时权限矩阵**
   - 制度按部门（`ALL` / `PROCUREMENT` / `FINANCE` / `RD` / `INFOSEC`）与三级密级（`1-公开` / `2-内部` / `3-机密`）受控管理。
   - Java 网关校验 JWT 后透传不可伪造的权限上下文至 Python 服务，**在数据库/检索层直接硬过滤切片**，绝不“先召回再靠提示词拦截”。
   - 内置 **RBAC 用户与权限矩阵管理中心**：支持在线新增/编辑用户角色、部门与密级，实时可视化“用户 × 制度”访问权限矩阵。
2. **智能意图路由 + 多轮上下文指代消解 + 实时安全流水线可视化**
   - 前置意图路由自动识别寒暄与权限引导（动态展示当前用户可查制度范围，不误触发拒答）；
   - 多会话持久化存储（`qa_session` / `qa_message`），自动读取近期对话历史完成多轮追问指代消解（如问完深圳住宿标准后追问“那部门经理呢？”）；
   - 每条回答附带 **5 步全链路安全处理流水线追踪条**（JWT 鉴权 → PII 脱敏 → 意图/指代消解 → Pre-Filtering 混合检索 → 原文溯源生成）。
3. **条款级解析 + 混合检索 + 全文高亮阅读 + RLHF 反馈闭环**
   - 针对红头文件按“第 X 章 / 第 X 条”完整切分并保留上下文元数据；融合 BM25 词法与语义向量检索（RRF 融合 + 特征重排），低置信度强制合规拒答；
   - 点击右侧任意引用条款可直接打开**制度全文阅读器并自动高亮定位该条**；
   - 每条回答支持 **👍 准确 / 👎 纠错原因反馈**，实时沉淀至审计日志形成 RAG 质量迭代闭环。
4. **PII 双端脱敏、合规驾驶舱与模型热配置中心**
   - 严格按 `身份证 -> 银行卡 -> 手机号 -> 邮箱 -> 企业工号` 顺序掩码脱敏，敏感明文不进入 AI 推理层与审计表；
   - 提供 **合规总览驾驶舱**（ECharts 7 日问答趋势 + 可见制度密级分布）与 **模型热配置中心**（在线切换 DeepSeek/通义千问/Gemini、本地 Ollama 私有化、离线原文溯源模式并一键测通，支持动态调节拒答阈值）。

---

## 3. 自动化离线评测实测结果（30 条标准集）

内置 [`data/eval_dataset.json`](data/eval_dataset.json)（20 条正常合规检索 + 5 条跨密级越权测试 + 5 条制度外拒答测试），本机实测多策略对比结果如下：

| 检索策略 | Recall@5 | MRR@5 | Top-1 引用准确率 | RBAC 越权拦截率 | 无依据拒答准确率 | P95 检索耗时 |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `vector_only`（纯向量） | 65.0% | 0.6500 | 65.0% | 100.0% | 100.0% | 7.6 ms |
| `bm25_only`（纯 BM25） | 100.0% | 1.0000 | 100.0% | 80.0% | 80.0% | 7.0 ms |
| **`hybrid_rerank`（混合检索 + 重排）** | **100.0%** | **1.0000** | **100.0%** | **100.0%** | **100.0%** | **11.0 ms** |

> 结论：纯向量对精确金额/条款号召回偏弱，纯 BM25 在低相关越权/库外问题上存在关键词误触发；混合检索 + RRF 特征重排在 **11ms P95 耗时**下同时实现 **100% 召回、100% Top-1 引用准确与 100% 越权/拒答防护**。

---

## 4. 快速启动指南

### 4.1 预置演示账号（密码统一：`GovRag@2026`）

| 账号 | 角色 | 部门 | 密级 | 权限演示效果 |
| :--- | :--- | :--- | :---: | :--- |
| `emp_zhang` | 普通员工 | 研发部 | 公开 (1) | 仅查公开差旅制度；问 500 万资金审批或招投标细则将被强制拦截拒答 |
| `mgr_li` | 部门经理 | 采购部 | 内部 (2) | 可查公开 + 信息安全 + 采购细则；问财务机密细则仍被拦截 |
| `fin_admin` | 风控管理员 | 财务部 | 机密 (3) | 全部制度可见 + 文档全生命周期管理 + 审计日志与离线评测看板 |

### 4.2 方式一：Windows 零 Docker 本地一键启动（推荐开发演示）
1. 复制 `.env.example` 为 `.env`（可选填写 `LLM_API_KEY` 或配置本地 Ollama；留空即可直接以离线原文溯源模式完整演示）。
2. 在 PowerShell 运行一键脚本：
   ```powershell
   .\scripts\start-local.ps1
   ```
3. 访问地址：
   - 前端控制台：`http://localhost:5173`
   - 后端 Swagger 文档：`http://localhost:8080/swagger-ui.html`
   - Python AI 健康检查：`http://127.0.0.1:8001/internal/v1/health`

### 4.3 方式二：Docker Compose 生产级部署（PostgreSQL pgvector + Redis + Nginx）
```bash
cp .env.example .env
docker compose up -d --build
# 部署后访问 http://localhost:8088
```

---

## 5. 规范软件工程文档与自动化测试

- 需求规格说明书（GB/T 8567 / IEEE 830）：[`docs/01-requirements-srs.md`](docs/01-requirements-srs.md)
- 概要设计、ER 库表与 API 契约：[`docs/02-architecture-and-db-design.md`](docs/02-architecture-and-db-design.md)
- 单元测试命令：
  - Python AI 服务：`cd ai-service-python && .\.venv\Scripts\python.exe -m pytest -v`
  - Java 业务后端：`cd backend-java && mvn test`
  - Vue 3 前端构建：`cd frontend-vue && npm run build`

---

## 6. 央国企 IT/科技岗简历写法参考（STAR 模板）

> **项目名称**：GovPolicyRAG —— 政企制度合规智能问答与安全审计平台（独立全栈研发）
> **技术栈**：Java 17、Spring Boot 3、Spring Security + JWT、MyBatis-Plus、PostgreSQL (pgvector)、Redis、Python FastAPI、Vue 3 + TypeScript + Element Plus、Docker Compose
>
> - **系统架构解耦**：针对政企内网知识问答的权限与合规痛点，设计“Java 核心业务与安全网关 + Python AI 检索微服务”双服务架构，内部通过共享密钥头与 `TraceId` 实现全链路鉴权与日志追踪；支持本地零依赖演示与 Docker 生产编排双模式运行。
> - **数据安全与合规治理**：实现基于“角色 + 部门 + 三级密级”的 **Pre-Filtering 前置权限过滤**（过滤下沉至数据库查询层，杜绝先召回再过滤导致的越权泄露）；开发 5 类 PII 敏感信息双端脱敏器（身份证/银行卡/手机号/邮箱/工号）与用户级滑动窗口限流，配套审计日志查询与 CSV 导出。
> - **RAG 检索精度优化与防幻觉**：针对红头文件设计按“章/条/款”结构化切分器，融合 BM25 稀疏词法与语义向量检索（RRF 融合 + 条款特征重排），并设定低置信度强制拒答策略与原文高亮溯源；抽象统一模型适配器，支持云端 OpenAI 兼容 API 与本地 Ollama 私有化部署（数据不出域）。
> - **工程质量与量化成果**：构建 30 条涵盖正常查询、跨密级越权与库外拒答的自动化评测集与 ECharts 可视化看板；相较纯向量检索，混合重排方案将 **Recall@5 与 Top-1 引用准确率由 65.0% 提升至 100.0%**，**RBAC 越权拦截率与无依据拒答率均达 100.0%**，单次检索 P95 耗时控制在 **11ms** 以内。
