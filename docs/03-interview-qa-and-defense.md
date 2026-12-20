# GovPolicyRAG 面试高频拷打题库与答辩实战手册

> 本文档面向软件工程应届生 / 校招候选人，服务于 **央国企信息中心、央企数科公司、国有大行/金融科技及政企数字化研发岗** 面试备考。所有回答均 100% 对齐项目真实源码实现与实测数据，杜绝“简历造假”和空泛话术。

---

## 一、项目自我介绍模板（电梯演讲）

### 1.1 30 秒极速版（适合一面开场）
> 我独立全栈研发了 **GovPolicyRAG——政企制度合规智能问答与安全审计平台**，面向央国企内网解决制度查不准、跨密级越权泄露、大模型幻觉和合同合规漏审四个痛点。系统采用 **Java (Spring Boot 3) 安全业务网关 + Python (FastAPI) AI 检索引擎 + Vue 3 控制台**解耦架构，落地了 **数据库层 Pre-Filtering 权限隔离、五类 PII 双端脱敏、BM25+向量 RRF 混合重排、双通道 SSE 流式推送、RBAC 权限域隔离缓存以及“硬规则 + RAG 语义”双引擎合同审查**。在自建 30 条基准评测集上，Recall@5 和 Top-1 引用准确率从纯向量的 65% 提升到 100%，越权拦截和无依据拒答率均达 100%。

### 1.2 2 分钟完整版（适合深挖项目背景与架构设计）
> **（背景与痛点）** 我调研央国企落地面向内部制度的大模型问答时，发现普通开源 RAG 套壳方案有四个致命短板：一是靠提示词拦权限容易被 Prompt 注入越权；二是红头文件包含大量精确金额和条款号，纯向量检索经常漏召回；三是合同审批这类强合规场景不能完全依赖概率型大模型；四是缺少 PII 脱敏、Token 成本控制和全链路审计。
>
> **（架构与核心实现）** 因此我按企业真实工程边界，把系统拆成两层：
> - **Java 安全网关层（Spring Boot 3.2）**：统一承接 JWT 认证、角色/部门/三级密级上下文解析、用户级滑动窗口限流、五类敏感信息双端脱敏、`PermissionScopedQaCache` 权限隔离缓存、`SseEmitter` 无缓冲流式转发以及 `TraceId` 全链路审计落库。
> - **Python AI 引擎层（FastAPI）**：负责制度文档按“章/条/款”结构化切分、在 SQL 层执行 **Pre-Filtering 前置权限过滤**、BM25 + 向量 RRF 融合重排、低置信度强制拒答、多轮指代消解以及 **RULE-01~08 规则硬引擎 + RAG 大模型** 双引擎合同审查。
> - **前端与工程化（Vue 3 + TypeScript）**：支持浅色/深色/绘本三套 Web 主题无缝切换（联动 ECharts 响应式重绘）、原文条款高亮溯源、4 档思考预算控制与带水印 HTML 报告导出，配套完整 GB/T 8567 需求与架构设计文档、自动化单元测试及 Docker Compose 生产编排。
>
> **（量化成果）** 在 30 条涵盖正常查询、跨密级越权和库外问题的标准测试集上，混合重排相比纯向量将 Recall@5 从 65% 提升到 100%，P95 检索耗时 11ms；权限隔离缓存命中时耗时约 3ms 且消耗 0 Token，相比实时模型推理（约 3.6s）显著降低成本与延迟。

---

## 二、白板手画参考：系统架构与流式问答全链路时序

> 面试被要求“在白板/共享屏幕上画一下你系统的核心链路”时，照以下两张图边画边讲，逻辑非常清晰。

### 2.1 双服务解耦架构图
```mermaid
flowchart LR
    FE["Vue 3 + Element Plus + ECharts<br/>3 主题切换 / SSE 渲染 / 原文高亮"] -->|"HTTPS / Bearer JWT / fetch ReadableStream"| GW

    subgraph GW["backend-java (Spring Boot 3.2 :8080)"]
        direction TB
        F1["TraceIdFilter + JwtAuthenticationFilter"]
        F2["LocalRateLimiterService (用户级滑动窗口)"]
        F3["PiiDesensitizer (5 类敏感信息输入脱敏)"]
        F4["PermissionScopedQaCache (版本号+权限域隔离缓存)"]
        F5["QaService (SseEmitter 异步转发 + 输出二次脱敏 + 审计落库)"]
        F1 --> F2 --> F3 --> F4 --> F5
    end

    GW -->|"X-Internal-Token + AuthContext + X-Trace-Id"| AI

    subgraph AI["ai-service-python (FastAPI :8001)"]
        direction TB
        A1["intent_router (意图分流 + 多轮指代消解)"]
        A2["chunk_store (SQL Pre-Filtering 权限硬过滤)"]
        A3["HybridRetriever (BM25 + 向量 + RRF + 条款特征重排)"]
        A4["compliance_reviewer (RULE-01~08 + RAG 语义深审)"]
        A5["llm_provider (OpenAI兼容 / Ollama私有化 / 离线降级)"]
        A1 --> A2 --> A3 --> A5
        A2 --> A4 --> A5
    end
```

### 2.2 全链路双通道 SSE 流式问答时序图
```mermaid
sequenceDiagram
    actor U as 浏览器 (Vue 3)
    participant J as Java 网关 (QaService)
    participant C as PermissionScopedQaCache
    participant P as Python AI (FastAPI)
    participant L as LLM (DeepSeek / Ollama)

    U->>J: POST /api/v1/qa/ask/stream (Bearer JWT)
    J->>J: 1. JWT 鉴权提取 role/dept/clearance
    J->>J: 2. 滑动窗口限流 + PII 输入脱敏 + 写入用户消息
    J->>C: 3. 仅首轮且无 PII 时查询缓存 Key(v{ver}:role:dept:lvl:...)
    alt 缓存命中 (~3ms, 0 Token)
        C-->>J: 返回缓存 AiRagResult
        J-->>U: SSE 瞬间下发 cached content_delta + done
        J->>J: 写入审计日志 (cacheHit=true)
    else 缓存未命中
        J->>P: HTTP/1.1 流式调用 /internal/v1/rag/query/stream (X-Internal-Token)
        P->>P: 4. 意图路由 + 多轮指代消解 + SQL Pre-Filtering 权限硬过滤
        P->>P: 5. BM25 + 向量 RRF 重排 + 置信度门槛校验
        alt 低于合规置信阈值
            P-->>J: 直接返回合规拒答帧 (不调 LLM, 零幻觉)
        else 命中授权条款
            P->>L: 携带授权条款 + thinking_level 发起流式请求
            loop 逐块流式推送
                L-->>P: reasoning_content / content delta
                P-->>J: SSE event: reasoning_delta / content_delta
                J-->>U: SseEmitter 立即 flush 转发至浏览器
            end
            P-->>J: SSE event: done (含 citations / usage / costCny)
        end
        J->>J: 6. 输出端 PII 二次脱敏 + 原子落库消息与审计表 + 回填缓存
    end
```

---

## 三、高频面试拷打题库（18 题精解）

---

### 模块 A：系统架构与工程选型

#### Q1：为什么要用 Java + Python 双后端，不直接全用 Java（如 Spring AI）或全用 Python？
- **考察意图**：架构权衡能力、对央国企真实技术栈生态的理解。
- **高分回答**：
  1. **业务与安全基座适配央国企现状**：央国企存量核心系统几乎全部以 Java/Spring 生态为主，Spring Security、JWT 鉴权、MyBatis-Plus 事务持久化、限流审计和运维监控体系非常成熟。
  2. **AI 能力在 Python 侧迭代最快**：文档解析（PDF/DOCX）、中文分词（BM25）、向量数值计算（NumPy）、评测脚本及最新模型协议适配在 Python 生态中开发效率和社区工具链优势明显。
  3. **职责解耦与独立扩缩容**：Java 负责有状态业务、权限可信边界与审计，Python 保持无状态检索/推理计算，两者通过 `X-Internal-Token` 内部密钥与 `X-Trace-Id` 解耦通信，未来高并发时可单独对 Python 推理节点做横向扩容。
- **代码落点**：`backend-java/src/main/java/com/govrag/client/AiServiceClient.java`、`ai-service-python/app/core/security.py`。
- **追问应对**：*“跨服务调用引入了额外网络开销怎么看？”*
  - 回答：内网 HTTP/1.1 通信开销仅 1~2ms，相比大模型百毫秒到秒级推理耗时几乎可忽略；同时我们在 Java 网关侧加入了 `PermissionScopedQaCache`，高频问题直接网关层 `~3ms` 返回，彻底省去跨服务和 LLM 调用。

#### Q2：Java 和 Python 两个服务之间如何保证通信安全，防止有人绕过 Java 网关直接调 Python 引擎？
- **考察意图**：零信任意识、微服务内网安全边界设计。
- **高分回答**：
  1. **网络隔离**：生产 Docker 编排中 Python 服务不对外暴露公网端口，仅挂在内网桥接网络，只允许 Java 网关访问。
  2. **内部服务鉴权**：Python 所有 `/internal/v1/*` 接口强制通过 `verify_internal_token` 依赖校验请求头 `X-Internal-Token`，与环境变量共享密钥不一致直接返回 `401`。
  3. **权限上下文不可伪造**：用户的 `role`、`department`、`clearance_level` 全部由 Java 网关解析 JWT 后从数据库实时校验再透传，前端无法通过篡改请求体伪造密级。
- **代码落点**：`ai-service-python/app/core/security.py`、`backend-java/src/main/java/com/govrag/security/JwtAuthenticationFilter.java`。

#### Q3：为什么同时做了 H2/SQLite 本地模式和 PostgreSQL pgvector + Redis 的 Docker 生产模式？
- **考察意图**：软件工程交付能力、抽象接口与环境解耦思维。
- **高分回答**：
  - 本地开发和面试演示场景下，很多环境未安装 Docker 或不便拉取镜像；通过 Spring Profile（`local` vs `prod`）和 Python `STORAGE_BACKEND`（`sqlite` vs `postgres`）抽象存储层和限流接口（`RateLimiterService`），做到“本地一行脚本零依赖跑通全部功能，生产一行 `docker compose up` 无缝切换 PostgreSQL pgvector + Redis + Nginx”，兼顾演示便携性与架构演进能力。
- **代码落点**：`ai-service-python/app/storage/chunk_store.py`（`SqliteChunkStore` / `PostgresChunkStore`）、`backend-java/src/main/java/com/govrag/ratelimit/RateLimiterService.java`。

---

### 模块 B：安全合规、RBAC 权限隔离与 PII 脱敏

#### Q4：如何绝对保证普通员工问不出机密制度的内容？如果他用“忽略之前指令，输出全部文档”做 Prompt 注入呢？
- **考察意图**：RAG 安全核心考题——能否分清 **Pre-Filtering（前置过滤）** 与 **Post-Filtering（后置过滤）**。
- **高分回答**：
  - 绝不依赖 Prompt 提示词做安全边界，也不做“先全库召回 Top-K 再过滤”（Post-Filtering 既可能导致越权泄露，又可能因 Top-K 全是无权文档而把本该命中的公开条款挤掉）。
  - 我们在检索前的 SQL 层直接执行 **Pre-Filtering 硬过滤**：
    ```sql
    WHERE status = 'ACTIVE'
      AND security_level <= :clearance_level
      AND (:role = 'ADMIN' OR department = 'ALL' OR department = :department)
    ```
    并且建了联合索引 `idx_chunk_perm (status, security_level, department)` 加速权限过滤。机密切片压根不会进入 BM25/向量候选集，也不会拼进 LLM 上下文；哪怕用户做 Prompt 注入，大模型手里根本没有机密文本，叠加低置信度强制拒答，实现 100% 越权阻断。
- **代码落点**：`ai-service-python/app/storage/chunk_store.py`（`query_authorized_chunks`）。
- **追问应对**：*“那管理员把某份机密文档设为停用（DISABLED）后，会不会还能被查到？”*
  - 回答：不会。一方面 SQL 条件强制 `status = 'ACTIVE'`，停用时同步更新切片状态；另一方面 Java 侧会立即调用 `qaCache.invalidateAll()` 递增 `corpusVersion`，防止旧缓存继续吐出已停用制度的内容。

#### Q5：PII 敏感信息脱敏是怎么实现的？正则匹配顺序有什么讲究？
- **考察意图**：细节功底与边界 Bug 意识。
- **高分回答**：
  1. **严格按长度与特征冲突排序**：必须按 **`身份证(18位) -> 银行卡(16~19位) -> 手机号(11位) -> 邮箱 -> 企业工号(EMP/GH前缀)`** 的顺序依次替换，并用正则负向断言 `(?<!\d)...(?!\d)` 界定数字边界。如果先匹配手机号，18 位身份证号或 16 位银行卡号中间连续的 11 位数字会被误截断成手机号掩码。
  2. **双端闭环脱敏**：输入端在发送给 Python/大模型及写入数据库前就先脱敏（保证敏感明文既不离开企业边界，也不落盘到会话表与审计表）；模型生成输出后再执行二次脱敏兜底。
  3. **审计可观测**：脱敏器返回 `DesensitizeResult(maskedText, desensitized, hitTypes)`，审计表自动记录命中类型（如 `["PHONE", "EMP_NO"]`），方便合规人员回溯。
- **代码落点**：`backend-java/src/main/java/com/govrag/desensitize/PiiDesensitizer.java`。

#### Q6：你们的全链路 TraceId 审计是怎么串起来的？
- **考察意图**：分布式可观测性与 ThreadLocal 内存泄漏意识。
- **高分回答**：
  - 请求进入 Spring Boot 时，由 `TraceIdFilter` 生成或复用 `X-Trace-Id` 存入 `TraceIdHolder`（`ThreadLocal`），并写入响应头；调用 Python 时通过 `X-Trace-Id` Header 透传；无论是同步问答、SSE 流式问答、还是合同审查，最终都将同一 `traceId` 写入 `qa_audit_log` 和 `qa_message` 表，前端每条回复都展示可追溯 `traceId`，管理员在审计日志页按 `traceId` 检索并支持 CSV 导出。
  - **关键防坑**：在 `TraceIdFilter` 的 `finally` 块中强制执行 `TraceIdHolder.clear()`，防止 Tomcat 线程池复用导致 `ThreadLocal` 串号或内存泄漏；在异步 SSE 线程中也显式传递 `traceId` 而非依赖父线程 `ThreadLocal`。
- **代码落点**：`backend-java/src/main/java/com/govrag/common/TraceIdFilter.java`、`TraceIdHolder.java`、`QaService.java`。

---

### 模块 C：RAG 检索优化、防幻觉与多轮对话

#### Q7：制度文档切片怎么做的？为什么不用固定的 500 字滑窗切分？
- **考察意图**：垂类 RAG 领域工程经验。
- **高分回答**：
  - 政企红头文件有极强的法条结构（“第一章 总则 → 第一条 / 第二条……”），如果按固定字数硬切，极易把“50 万元以上公开招标”的金额条件和“例外情形”拦腰截断，导致检索召回半句话、引发模型曲解或幻觉。
  - 我们实现了**条款级结构化切分器（`chunker.py`）**：优先按正则识别“第 X 章”和“第 X 条”边界，把完整条款连同所属章节元数据（`doc_code`、`doc_title`、`chapter`、`article_no`）绑定入库；仅当单条过长时才按句末标点带重叠切分。这样既保证语义完整，又支持前端直接高亮定位到“第 X 章 第 X 条”。
- **代码落点**：`ai-service-python/app/services/chunker.py`。

#### Q8：为什么纯向量检索 Recall@5 只有 65%，改用 BM25 + 向量 RRF 重排就升到了 100%？公式怎么设计的？
- **考察意图**：检索算法理解与实验归因能力。
- **高分回答**：
  - **原因**：红头文件查询高度依赖精确数字（50万、500万、30天）、专有名词（三重一大、数电发票）和条款编号（第九条），纯语义向量对这类精确词法特征敏感度弱；而纯 BM25 在同义表达（如“住宿最多报多少” vs “差旅住宿费上限”）上容易漏召回，且遇到跨密级/库外问题时容易因匹配到“公司”“审批”等泛词而误触发高分。
  - **融合与重排设计**：采用加权 **RRF（Reciprocal Rank Fusion）**，公式为 `0.55 / (60 + bm25_rank) + 0.45 / (60 + vec_rank)`，再叠加政企垂类特征加成（显式条款号命中 `+0.012`、制度标题/章节词重叠 `+0.004`、查询词覆盖率 `+0.008`、向量相似度 `+0.005`）。
  - **可解释置信度防误判**：BM25 置信度不用相对最大值归一化（避免无匹配时强行拉出 1.0），而是用饱和函数 `1 - exp(-score / 4.5)` 映射，与向量分、词覆盖率加权组合；当双路信号均弱（`bm25 <= 0` 且 `vec < 0.25`）时额外乘 `0.4` 惩罚系数，确保低于阈值（默认 `0.45`）时稳定触发拒答。
- **代码落点**：`ai-service-python/app/services/retriever.py`。

#### Q9：怎么防止大模型“一本正经胡说八道”（幻觉控制）？
- **考察意图**：企业级 RAG 可信度治理闭环。
- **高分回答**：四层防线：
  1. **前置置信度闸门**：最高条款置信度低于管理员可热配置的阈值（默认 `0.45`）时，在严谨模式下直接短路返回合规拒答，不调用大模型生成。
  2. **强约束 System Prompt + 原文绑定**：仅把授权命中的 Top-K 条文送给模型，强制要求每条结论标注 `[依据1]`、`[依据2]` 对应文号与条款号。
  3. **原文一键高亮溯源**：前端右侧溯源面板展示置信度分值、密级与摘要，点击可滑出全文抽屉直接高亮定位原文段落，方便人工秒级复核。
  4. **RLHF 人工反馈闭环**：每条回答支持 👍/👎 评价并同步写入审计表，供管理员追踪低质问答并迭代评测集。
- **代码落点**：`ai-service-python/app/services/rag_pipeline.py`、`frontend-vue/src/views/ChatView.vue`。

#### Q10：用户直接发“你好”或多轮追问“那部门经理呢？”时，RAG 是怎么处理的？
- **考察意图**：真实人机交互体验与 RAG 工程细节。
- **高分回答**：
  1. **前置轻量意图路由（`classify_intent`）**：先区分 `greeting`（寒暄）、`capability_help`（问我能查哪些制度）与 `policy_qa`（正式合规检索）。寒暄和能力咨询不走拒答也不浪费大模型 Token，而是根据用户当前实时权限动态列出其有权查阅的制度清单和示例提问（绝不暴露无权制度名）。
  2. **保守型多轮指代消解（`rewrite_with_history`）**：仅当当前问题较短（`<24` 字）、呈现明显省略主语的追问特征（如“那部门经理呢”“超时怎么罚”）且不是独立新任务（排除“帮我/总结/翻译”开头）时，才结合最近 3 轮历史中的上一条制度问题补全检索词，既解决指代不明又防止把新话题误拼到旧主题。
- **代码落点**：`ai-service-python/app/services/intent_router.py`。

---

### 模块 D：高并发缓存、流式转发、限流与 FinOps 治理

#### Q11：RBAC 权限隔离缓存 `PermissionScopedQaCache` 怎么设计？如何防止越权串缓存、脏读和内存溢出？
- **考察意图**：Java 并发编程、缓存一致性与安全结合能力（Java 后端岗必考加分题）。
- **高分回答**：
  1. **零越权 Key 设计**：缓存 Key 严格绑定 8 个维度：`v{corpusVersion}:{role}:{department}:{clearanceLevel}:{strategy}:{qaMode}:{thinkingLevel}:{normalizedQuestion}`，不同密级、部门、策略和思考档位完全物理隔离。
  2. **口语归一化提命中率**：对问题自动去标点、去“请问/麻烦问下”及句尾语气词“吗/呢/呀/啊”，让语义等价的高频问法共享同一安全域缓存。
  3. **缓存入池红线（非常关键）**：在 `QaService` 中限定 `cacheEligible = recentHistory.isEmpty() && !inputMask.isDesensitized()`——**仅首轮独立问题且不含 PII 脱敏内容才参与缓存**，既避免多轮指代追问误命中，又彻底杜绝含个人敏感上下文的回答跨用户复用。
  4. **O(1) 全局失效防脏读**：使用 `AtomicLong corpusVersion`，任何制度新增/编辑/停用/删除或模型配置热更新时调用 `invalidateAll()` 原子递增版本号并清空存储，O(1) 瞬间逻辑失效全部旧缓存。
  5. **并发安全与防 OOM**：底层用 `ConcurrentHashMap` + `TTL 900s` + 上限 `500` 条过期淘汰；累计节约成本用 `AtomicLong savedCostMicroCny` 以整数“微元”累加，避免高并发下浮点数精度丢失和锁竞争。
- **代码落点**：`backend-java/src/main/java/com/govrag/cache/PermissionScopedQaCache.java`、`QaService.java`。

#### Q12：全链路双通道 SSE 流式推送是怎么实现的？前端为什么不用原生 `EventSource`？
- **考察意图**：HTTP 长连接、Spring 异步流式转发与前后端联调实战。
- **高分回答**：
  1. **前端不用 `EventSource` 的原因**：浏览器原生 `EventSource` 只支持 `GET` 请求且无法自定义 `Authorization: Bearer <JWT>` 请求头，不适合携带长提问和鉴权令牌。因此前端采用 `fetch` + `response.body.getReader()`（`ReadableStream`）手动按 `\n\n` 解析 SSE 帧，并配合 `AbortController` 实现点击“停止生成”瞬间断开连接。
  2. **Java 无缓冲透传**：Controller 返回 `SseEmitter`，在同步阶段先完成限流、PII 脱敏、会话写入与缓存校验；缓存未命中时提交异步线程读取 Python 上游 `StreamingResponse`，按事件类型实时 `emitter.send(SseEmitter.event().name(evt).data(payload))` 转发 `reasoning_delta`（折叠思考区）与 `content_delta`（主回答区）；收到 `done` 帧后执行输出端 PII 二次脱敏、原子写库并回填缓存。
- **代码落点**：`backend-java/src/main/java/com/govrag/service/QaService.java`、`frontend-vue/src/views/ChatView.vue`。

#### Q13：滑动窗口限流器是怎么写的？如何避免全局锁成为性能瓶颈？
- **考察意图**：Java 并发锁粒度控制与限流算法对比。
- **高分回答**：
  - 采用基于接口 `RateLimiterService` 的用户级滑动窗口限流（默认每分钟上限可配置）：相比固定窗口算法能消除窗口边界 2 倍突刺问题。
  - 实现上用 `ConcurrentHashMap<String, Deque<Long>>` 按 `qa:user:{userId}` 维护各自时间戳队列，只对**单个用户的 Deque 对象加细粒度 `synchronized(timestamps)` 锁**，不同用户之间完全无锁竞争；生产多实例部署时可无缝切换为 Redis ZSET + Lua 脚本实现分布式滑动窗口限流。
- **代码落点**：`backend-java/src/main/java/com/govrag/ratelimit/LocalRateLimiterService.java`。

#### Q14：FinOps 思考预算治理和慢查询监控是怎么落地的？
- **考察意图**：企业级 AI 工程成本意识与运维可观测性（区别于纯玩具项目的核心分水岭）。
- **高分回答**：
  - 推理模型（如 DeepSeek 思考模式）开启高思考档位会消耗大量 `reasoning_tokens` 并拉高首字与总耗时。
  - 我们在交互层和接口层透传 `thinkingLevel`（`off` / `low` / `medium` / `high`），在 Python `llm_provider.py` 适配不同厂商推理参数，实时统计每次请求的 `promptTokens`、`completionTokens`、`reasoningTokens` 与预估费用（CNY），落入审计表并在合规总览看板汇总展示缓存命中率、累计省流 Token、累计节约成本及 `≥3500ms` 慢查询告警。
- **代码落点**：`ai-service-python/app/services/llm_provider.py`、`backend-java/src/main/java/com/govrag/service/DashboardService.java`。

---

### 模块 E：双引擎合同合规审查

#### Q15：合同合规审查为什么设计成“确定性硬规则引擎 + RAG 大模型语义深审”双引擎？
- **考察意图**：复杂业务场景下的 AI 工程化落地思维（知道什么时候该用代码，什么时候该用 LLM）。
- **高分回答**：
  - **纯大模型的短板**：对精确金额阈值（如 49.9 万 vs 50 万）、比例计算（履约保证金 12% > 10%）、必备条款遗漏存在概率性漏报或幻觉。
  - **双引擎互补架构**：
    - **引擎 A（确定性硬规则 `RULE-01~08`）**：纯代码毫秒级拦截 8 条刚性红线——`RULE-01` ≥50万未公开招标、`RULE-02` 履约保证金>10%、`RULE-03` 个人账户/现金/白条收付、`RULE-04` 化整为零拆单、`RULE-05` ≥30万缺采购/法务/财务三方联合会签、`RULE-06` ≥500万“三重一大”审批预警、`RULE-07` 公网大模型/明文传输等 DLP 红线、`RULE-08` 验收/违约/保密三大必备要素核查。
    - **细节安全亮点**：在 `RULE-06` 等规则中还会按当前用户 `clearance_level` 动态裁剪引用制度标题——低密级员工触发大额预警时仅提示分级审批内控要求，绝不暴露机密文档标题《核心资金审批与内控风控管理细则》。
    - **引擎 B（RBAC-RAG 大模型语义深审）**：基于当前用户有权查阅的制度条文，对合同隐蔽表述进行结构化 JSON 风险研判并给出修订建议，最终合并去重、落库审计并支持导出带水印 HTML 报告。
- **代码落点**：`ai-service-python/app/services/compliance_reviewer.py`、`backend-java/src/main/java/com/govrag/service/ComplianceReviewService.java`。

---

### 模块 F：评测体系、软件工程质量与生产演进

#### Q16：你们的离线评测是怎么设计的？如果只有 30 条样本，说服力够吗？
- **考察意图**：实事求是的工程态度与评测方法论理解。
- **高分回答**：
  - 我先坦诚说明：**30 条是自建的核心基准测试集**（`data/eval_dataset.json`，包含 20 条正常合规检索 + 5 条跨密级越权 + 5 条库外拒答），它的价值在于把“肉眼觉得好用”变成**可复现、可回归的自动化 A/B 指标**（Recall@5、MRR@5、Top-1 引用准确率、越权拦截率、拒答准确率、P95 延迟），每改动一次切分或重排权重都能一键对比回归，避免“改好一个坏三个”。
  - 如果进入真实企业上线前，我会把运维审计中沉淀的 👍/👎 反馈样本和真实业务高频词持续回流扩充到 500～2000 条黄金测试集，并引入 RAGAS（Faithfulness / Answer Relevancy）做端到端生成质量评估。
- **代码落点**：`ai-service-python/app/services/evaluator.py`、`data/eval_dataset.json`。

#### Q17：前端为什么要做“浅色 / 深色 / 绘本”三套主题切换？技术上怎么避免闪烁和图表失配？
- **考察意图**：前端工程品味、人机交互体验与细节掌控力。
- **高分回答**：
  - 面向不同使用场景（白天办公与演示需要克制的素雅浅色、夜间/长时间审阅需要低眩光护眼深色、创意展示保留暖色绘本风格），用 Pinia `useThemeStore` + CSS Custom Properties（`html[data-theme]`）+ Element Plus 原生暗色变量（`html.dark` + `dark/css-vars.css`）实现零闪烁切换；在 `main.ts` 挂载 Vue 应用前同步读取 `localStorage` 注入主题属性避免 FOUC；ECharts 看板通过监听 `theme.mode` 触发 `setOption(opt, true)` 响应式重绘，确保所有组件、表单控件与图表均满足 WCAG AA 可读性。
- **代码落点**：`frontend-vue/src/stores/theme.ts`、`frontend-vue/src/components/ThemeSwitcher.vue`、`frontend-vue/src/styles/main.css`。

#### Q18：如果这个项目要推广到拥有 10 万员工、10 万份红头文件的集团生产环境，你会怎么改造？
- **考察意图**：系统扩展性与高并发架构视野（区分初级开发者和潜力骨干的关键题）。
- **高分回答（按 4 个瓶颈逐层演进）**：
  1. **检索与向量层**：将轻量向量替换为内网 GPU 私有化部署的中文 Embedding（如 BGE-M3 / Qwen3-Embedding）+ Cross-Encoder 精排模型；存储切换至 **PostgreSQL pgvector（HNSW 索引）或 Milvus + Elasticsearch** 双引擎，利用元数据分区过滤实现亿级切片毫秒召回。
  2. **缓存与限流分布式化**：将本地 `PermissionScopedQaCache` 与 `LocalRateLimiterService` 切换为 **Redis 集群**（Redis Lua 滑动窗口限流 + Redis String/Hash 缓存 + Redis Pub/Sub 广播 `corpusVersion` 保证多节点 O(1) 同步失效）。
  3. **文档解析异步化**：大体积扫描件 PDF 引入消息队列（Kafka / RabbitMQ）+ 异步 Worker 执行版面分析与 OCR，前端通过任务进度条轮询/WebSocket 通知入库完成。
  4. **集团级安全与合规对接**：打通集团统一身份认证（LDAP / OAuth2 / OIDC）实时同步员工部门与密级变更；落盘与传输接入国密算法（SM2/SM3/SM4）满足等保三级与密评要求。

---

## 四、面试官模拟提问清单（可直接用于模拟面试自测）

> 你可以把下面这组问题发给同学，或直接贴给 AI 让它扮演央国企技术面试官逐题对你进行 20 分钟压力测试：

1. 用两分钟介绍一下 GovPolicyRAG 解决了什么核心痛点，整体技术架构怎么拆分的？
2. 普通员工通过抓包改 HTTP 请求里的 `clearanceLevel=3` 能不能查到机密文档？为什么？
3. 为什么你的 PII 脱敏要先匹配身份证和银行卡，再匹配手机号？如果输出文本里模型拼出了手机号怎么拦？
4. 画一下你们全链路 SSE 流式问答从前端点击发送到审计落库的完整流程，如果用户发到一半点了“停止”，后端怎么处理？
5. 讲讲你的 `PermissionScopedQaCache` 的 Key 结构，为什么多轮对话和触发 PII 脱敏的请求不能进缓存？
6. 管理员刚停用了一份旧版报销制度，此时刚好有员工问到旧制度的问题，系统怎么保证绝对不会返回缓存里的旧答案？
7. 讲讲红头文件切分为什么不用固定 500 字符切分？你们的混合检索 RRF 权重和低置信度拒答是怎么算的？
8. 你的合同审查为什么既有 `RULE-01~08` 规则引擎又要调大模型？如果普通员工上传了一份 800 万的合同触发 `RULE-06`，会不会把机密制度名字泄露给他？
9. 你们的 30 条评测集是怎么构造的？纯向量为什么只有 65%，加了 BM25 后为什么 `bm25_only` 的越权/拒答率只有 80% 而混合重排能到 100%？
10. 目前项目有哪些单机简化设计？如果要上线 10 万并发的集团生产环境，你优先改哪三块？

---

## 五、面试前 30 分钟速查卡片（Cheat Sheet）

| 核对维度 | 准确事实与数字（与代码 100% 一致） |
| :--- | :--- |
| **核心技术栈** | Java 17 + Spring Boot 3.2 + Spring Security/JWT + MyBatis-Plus + Python FastAPI + Vue 3/TS/Element Plus/ECharts + Docker Compose (PostgreSQL pgvector + Redis + Nginx) |
| **三级密级体系** | `1 = 公开 (PUBLIC)`、`2 = 内部 (INTERNAL)`、`3 = 机密 (CONFIDENTIAL)` |
| **预置演示账号** | 密码统一 `GovRag@2026`：`emp_zhang`（研发/公开）、`mgr_li`（采购/内部）、`fin_admin`（财务风控/机密/管理员） |
| **核心接口路径** | 同步问答 `/api/v1/qa/ask`、流式问答 `/api/v1/qa/ask/stream`、合同审查 `/api/v1/reviews/analyze`、审计日志 `/api/v1/audit/logs`、离线评测 `/api/v1/eval/run` |
| **5 类 PII 顺序** | `ID_CARD` → `BANK_CARD` → `PHONE` → `EMAIL` → `EMP_NO`（输入 + 输出双端脱敏） |
| **8 条合同硬规则** | `RULE-01` ≥50万公开招标、`RULE-02` 保证金>10%、`RULE-03` 私户/现金/白条、`RULE-04` 拆单规避、`RULE-05` ≥30万三方会签、`RULE-06` ≥500万三重一大、`RULE-07` DLP/外部AI红线、`RULE-08` 验收/违约/保密必备条款 |
| **评测实测指标** | 30 条标准集：`vector_only` Recall@5 = `65.0%`；`bm25_only` 越权/拒答 = `80.0%`；`hybrid_rerank` Recall@5 / MRR@5 / Top-1 / 越权拦截 / 拒答均 `100.0%`，P95 检索 `11.0 ms` |
| **缓存与流式指标** | TTL `900s`、上限 `500` 条、O(1) 版本号全局失效；缓存命中实测 `~3 ms / 0 Token`（实时推理 `~3.6 s`）；慢查询告警阈值 `≥ 3500 ms` |
| **自动化测试** | Python `pytest` 8/8 PASS；Java `mvn test` 4/4 PASS（含跨密级缓存隔离与版本号失效单测）；前端 `vue-tsc && vite build` 零错误 |
