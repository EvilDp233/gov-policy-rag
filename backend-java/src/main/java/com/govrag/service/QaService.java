package com.govrag.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.govrag.cache.PermissionScopedQaCache;
import com.govrag.client.AiServiceClient;
import com.govrag.common.BizException;
import com.govrag.common.ErrorCode;
import com.govrag.common.TraceIdHolder;
import com.govrag.desensitize.DesensitizeResult;
import com.govrag.desensitize.PiiDesensitizer;
import com.govrag.dto.CitationDto;
import com.govrag.dto.QaAskRequest;
import com.govrag.entity.QaAuditLog;
import com.govrag.entity.QaMessage;
import com.govrag.entity.QaSession;
import com.govrag.mapper.QaAuditLogMapper;
import com.govrag.mapper.QaMessageMapper;
import com.govrag.mapper.QaSessionMapper;
import com.govrag.ratelimit.RateLimiterService;
import com.govrag.security.SecurityLevel;
import com.govrag.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Service
public class QaService {

    private static final Logger log = LoggerFactory.getLogger(QaService.class);
    private static final Set<String> VALID_STRATEGIES = Set.of("hybrid_rerank", "vector_only", "bm25_only");
    private static final int SLOW_QUERY_THRESHOLD_MS = 3500;

    private final PiiDesensitizer piiDesensitizer;
    private final RateLimiterService rateLimiterService;
    private final AiServiceClient aiServiceClient;
    private final PermissionScopedQaCache qaCache;
    private final QaAuditLogMapper auditLogMapper;
    private final QaSessionMapper sessionMapper;
    private final QaMessageMapper messageMapper;
    private final ObjectMapper objectMapper;
    private final int maxRequestsPerMinute;

    public QaService(
            PiiDesensitizer piiDesensitizer,
            RateLimiterService rateLimiterService,
            AiServiceClient aiServiceClient,
            PermissionScopedQaCache qaCache,
            QaAuditLogMapper auditLogMapper,
            QaSessionMapper sessionMapper,
            QaMessageMapper messageMapper,
            ObjectMapper objectMapper,
            @Value("${govrag.rate-limit.qa-requests-per-minute:30}") int maxRequestsPerMinute
    ) {
        this.piiDesensitizer = piiDesensitizer;
        this.rateLimiterService = rateLimiterService;
        this.aiServiceClient = aiServiceClient;
        this.qaCache = qaCache;
        this.auditLogMapper = auditLogMapper;
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.objectMapper = objectMapper;
        this.maxRequestsPerMinute = maxRequestsPerMinute;
    }

    public List<Map<String, Object>> listSessions(UserPrincipal user) {
        List<QaSession> list = sessionMapper.selectList(
                new LambdaQueryWrapper<QaSession>()
                        .eq(QaSession::getUserId, user.getUserId())
                        .orderByDesc(QaSession::getUpdatedAt, QaSession::getId)
        );
        return list.stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("title", s.getTitle());
            m.put("createdAt", s.getCreatedAt());
            m.put("updatedAt", s.getUpdatedAt());
            return m;
        }).toList();
    }

    public Map<String, Object> createSession(UserPrincipal user, String title) {
        LocalDateTime now = LocalDateTime.now();
        QaSession s = new QaSession();
        s.setUserId(user.getUserId());
        s.setTitle(title != null && !title.isBlank() ? title.trim() : "新合规会话");
        s.setCreatedAt(now);
        s.setUpdatedAt(now);
        sessionMapper.insert(s);
        return Map.of("id", s.getId(), "title", s.getTitle(), "createdAt", s.getCreatedAt(), "updatedAt", s.getUpdatedAt());
    }

    public void deleteSession(UserPrincipal user, Long sessionId) {
        QaSession s = requireOwnedSession(user, sessionId);
        messageMapper.delete(new LambdaQueryWrapper<QaMessage>().eq(QaMessage::getSessionId, s.getId()));
        sessionMapper.deleteById(s.getId());
    }

    public List<Map<String, Object>> getSessionMessages(UserPrincipal user, Long sessionId) {
        requireOwnedSession(user, sessionId);
        List<QaMessage> msgs = messageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getSessionId, sessionId)
                        .orderByAsc(QaMessage::getId)
        );
        return msgs.stream().map(msg -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", msg.getId());
            m.put("sessionId", msg.getSessionId());
            m.put("traceId", msg.getTraceId());
            m.put("role", msg.getRole());
            m.put("content", msg.getContent());
            m.put("meta", parseMetaSafe(msg.getMetaJson()));
            m.put("feedback", msg.getFeedback());
            m.put("feedbackNote", msg.getFeedbackNote());
            m.put("createdAt", msg.getCreatedAt());
            return m;
        }).toList();
    }

    public Map<String, Object> submitFeedback(UserPrincipal user, Long messageId, String feedback, String note) {
        QaMessage msg = messageMapper.selectById(messageId);
        if (msg == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "消息记录不存在");
        }
        requireOwnedSession(user, msg.getSessionId());
        String fb = feedback != null ? feedback.trim().toUpperCase() : "";
        if (!"UP".equals(fb) && !"DOWN".equals(fb)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "反馈类型仅支持 UP 或 DOWN");
        }
        msg.setFeedback(fb);
        msg.setFeedbackNote(note != null ? note.trim() : null);
        messageMapper.updateById(msg);

        // 同步沉淀至全链路审计表，构建 RAG 质量反馈闭环
        if (msg.getTraceId() != null) {
            QaAuditLog audit = auditLogMapper.selectOne(
                    new LambdaQueryWrapper<QaAuditLog>().eq(QaAuditLog::getTraceId, msg.getTraceId())
            );
            if (audit != null) {
                audit.setFeedback(fb);
                audit.setFeedbackNote(msg.getFeedbackNote());
                auditLogMapper.updateById(audit);
            }
        }
        return Map.of("messageId", msg.getId(), "feedback", fb, "feedbackNote", msg.getFeedbackNote() != null ? msg.getFeedbackNote() : "");
    }

    public CitationDto.QaAskResponse ask(UserPrincipal user, QaAskRequest req) {
        long startNs = System.nanoTime();
        String traceId = TraceIdHolder.getOrGenerate();

        // 1. 用户级频率限流
        if (!rateLimiterService.tryAcquire("qa:user:" + user.getUserId(), maxRequestsPerMinute)) {
            throw new BizException(ErrorCode.RATE_LIMITED, "提问频率超过限制（每分钟最多 " + maxRequestsPerMinute + " 次）");
        }

        // 2. 校验检索策略、对话模式与思考深度档位
        String strategy = (req.getStrategy() != null && VALID_STRATEGIES.contains(req.getStrategy()))
                ? req.getStrategy()
                : "hybrid_rerank";
        String qaMode = "general".equalsIgnoreCase(req.getQaMode()) ? "general" : "strict";
        String thinkingLevel = req.getThinkingLevel();
        if (thinkingLevel != null && !Set.of("off", "low", "medium", "high").contains(thinkingLevel.toLowerCase())) {
            thinkingLevel = null;
        }
        int topK = req.getTopK() != null ? req.getTopK() : 5;

        // 3. 输入端敏感信息（PII）脱敏——敏感明文绝不送往 AI 微服务、会话表和审计库
        DesensitizeResult inputMask = piiDesensitizer.desensitize(req.getQuestion().trim());

        // 4. 绑定或自动创建持久化会话，并加载最近 3 轮历史用于多轮指代消解
        QaSession session = resolveOrCreateSession(user, req.getSessionId(), inputMask.getMaskedText());
        List<Map<String, String>> recentHistory = loadRecentHistory(session.getId());

        // 5. 写入脱敏后的用户消息
        QaMessage userMsg = new QaMessage();
        userMsg.setSessionId(session.getId());
        userMsg.setTraceId(traceId);
        userMsg.setRole("user");
        userMsg.setContent(inputMask.getMaskedText());
        userMsg.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(userMsg);

        List<Map<String, Object>> gatewaySteps = buildGatewaySteps(user, inputMask);

        // 6. RBAC 权限隔离缓存查询（仅首轮、无 PII 脱敏的独立问题参与缓存，防止多轮指代误命中或个人上下文泄露）
        boolean cacheEligible = recentHistory.isEmpty() && !inputMask.isDesensitized();
        String cacheKey = cacheEligible
                ? qaCache.buildKey(user, strategy, qaMode, thinkingLevel, inputMask.getMaskedText())
                : null;
        AiServiceClient.AiRagResult cached = cacheEligible ? qaCache.get(cacheKey) : null;
        boolean cacheHit = cached != null;

        AiServiceClient.AiRagResult aiRes;
        if (cacheHit) {
            aiRes = cached;
        } else {
            // 7. 未命中则调用 Python AI 微服务（强制透传服务端解析的 JWT 权限上下文、思考档位与历史对话）
            aiRes = aiServiceClient.queryRag(
                    inputMask.getMaskedText(), user, strategy, qaMode, thinkingLevel, topK, traceId, recentHistory
            );
            if (isCacheableResult(cacheEligible, aiRes)) {
                qaCache.put(cacheKey, aiRes);
            }
        }

        return finalizeAndPersistResponse(user, session, traceId, startNs, inputMask, gatewaySteps, aiRes, cacheHit);
    }

    /**
     * 全链路 SSE 双流式问答（思考链 reasoning_delta + 正文 content_delta 实时推送）：
     * 1) 同步完成限流、PII 输入脱敏、会话落库；
     * 2) 优先检查 RBAC 权限隔离缓存，命中时毫秒级秒回并节省全部 Token；
     * 3) 未命中则异步线程消费 Python SSE 流并无缓冲转发至浏览器 SseEmitter；
     * 4) 流结束收到 done 帧后执行输出二次脱敏，原子落盘助手消息与全链路审计日志，并回填缓存。
     */
    public SseEmitter askStream(UserPrincipal user, QaAskRequest req) {
        long startNs = System.nanoTime();
        String traceId = TraceIdHolder.getOrGenerate();

        if (!rateLimiterService.tryAcquire("qa:user:" + user.getUserId(), maxRequestsPerMinute)) {
            throw new BizException(ErrorCode.RATE_LIMITED, "提问频率超过限制（每分钟最多 " + maxRequestsPerMinute + " 次）");
        }

        String strategy = (req.getStrategy() != null && VALID_STRATEGIES.contains(req.getStrategy()))
                ? req.getStrategy()
                : "hybrid_rerank";
        String qaMode = "general".equalsIgnoreCase(req.getQaMode()) ? "general" : "strict";
        String thinkingLevel = req.getThinkingLevel();
        if (thinkingLevel != null && !Set.of("off", "low", "medium", "high").contains(thinkingLevel.toLowerCase())) {
            thinkingLevel = null;
        }
        int topK = req.getTopK() != null ? req.getTopK() : 5;

        DesensitizeResult inputMask = piiDesensitizer.desensitize(req.getQuestion().trim());
        QaSession session = resolveOrCreateSession(user, req.getSessionId(), inputMask.getMaskedText());
        List<Map<String, String>> recentHistory = loadRecentHistory(session.getId());

        QaMessage userMsg = new QaMessage();
        userMsg.setSessionId(session.getId());
        userMsg.setTraceId(traceId);
        userMsg.setRole("user");
        userMsg.setContent(inputMask.getMaskedText());
        userMsg.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(userMsg);

        List<Map<String, Object>> gatewaySteps = buildGatewaySteps(user, inputMask);

        boolean cacheEligible = recentHistory.isEmpty() && !inputMask.isDesensitized();
        String cacheKey = cacheEligible
                ? qaCache.buildKey(user, strategy, qaMode, thinkingLevel, inputMask.getMaskedText())
                : null;
        AiServiceClient.AiRagResult cached = cacheEligible ? qaCache.get(cacheKey) : null;

        SseEmitter emitter = new SseEmitter(120_000L);
        AtomicBoolean closed = new AtomicBoolean(false);
        emitter.onCompletion(() -> closed.set(true));
        emitter.onTimeout(() -> closed.set(true));
        emitter.onError(ex -> closed.set(true));

        final String finalThinking = thinkingLevel;
        CompletableFuture.runAsync(() -> {
            TraceIdHolder.set(traceId);
            try {
                // 推送网关安全检查帧
                Map<String, Object> gwEvent = new LinkedHashMap<>();
                gwEvent.put("type", "gateway");
                gwEvent.put("sessionId", session.getId());
                gwEvent.put("traceId", traceId);
                gwEvent.put("desensitized", inputMask.isDesensitized());
                gwEvent.put("desensitizeTypes", inputMask.getTypes());
                gwEvent.put("questionMasked", inputMask.getMaskedText());
                gwEvent.put("pipelineSteps", gatewaySteps);
                sendSseSafe(emitter, closed, gwEvent);

                if (cached != null) {
                    CitationDto.QaAskResponse finalResp = finalizeAndPersistResponse(
                            user, session, traceId, startNs, inputMask, gatewaySteps, cached, true
                    );
                    Map<String, Object> metaEvent = new LinkedHashMap<>();
                    metaEvent.put("type", "meta");
                    metaEvent.put("intent", finalResp.getIntent());
                    metaEvent.put("rewrittenQuery", finalResp.getRewrittenQuery());
                    metaEvent.put("thinkingLevel", finalResp.getThinkingLevel());
                    metaEvent.put("retrievalStrategy", finalResp.getRetrievalStrategy());
                    metaEvent.put("authorizedPoolSize", finalResp.getAuthorizedPoolSize());
                    metaEvent.put("maxConfidence", finalResp.getMaxConfidence());
                    metaEvent.put("citations", finalResp.getCitations());
                    metaEvent.put("pipelineSteps", finalResp.getPipelineSteps());
                    metaEvent.put("cacheHit", true);
                    sendSseSafe(emitter, closed, metaEvent);

                    if (finalResp.getReasoningContent() != null && !finalResp.getReasoningContent().isBlank()) {
                        sendSseSafe(emitter, closed, Map.of("type", "reasoning_delta", "delta", finalResp.getReasoningContent()));
                    }
                    sendSseSafe(emitter, closed, Map.of("type", "content_delta", "delta", finalResp.getAnswer()));
                    sendSseSafe(emitter, closed, Map.of("type", "done", "data", finalResp));
                    if (!closed.get()) {
                        emitter.complete();
                    }
                    return;
                }

                aiServiceClient.streamRag(
                        inputMask.getMaskedText(), user, strategy, qaMode, finalThinking, topK, traceId, recentHistory,
                        node -> {
                            if (closed.get()) {
                                return;
                            }
                            String type = node.path("type").asText("");
                            if ("meta".equals(type)) {
                                AiServiceClient.AiRagResult metaParsed = aiServiceClient.parseRagResultNode(node, strategy);
                                List<Map<String, Object>> mergedSteps = new ArrayList<>(gatewaySteps);
                                if (metaParsed.pipelineSteps() != null) {
                                    mergedSteps.addAll(metaParsed.pipelineSteps());
                                }
                                Map<String, Object> out = new LinkedHashMap<>();
                                out.put("type", "meta");
                                out.put("intent", metaParsed.intent());
                                out.put("rewrittenQuery", metaParsed.rewrittenQuery());
                                out.put("thinkingLevel", metaParsed.thinkingLevel());
                                out.put("retrievalStrategy", metaParsed.retrievalStrategy());
                                out.put("authorizedPoolSize", metaParsed.authorizedPoolSize());
                                out.put("maxConfidence", metaParsed.maxConfidence());
                                out.put("citations", metaParsed.citations());
                                out.put("pipelineSteps", mergedSteps);
                                sendSseSafe(emitter, closed, out);
                            } else if ("reasoning_delta".equals(type) || "content_delta".equals(type)) {
                                sendSseSafe(emitter, closed, Map.of("type", type, "delta", node.path("delta").asText("")));
                            } else if ("done".equals(type)) {
                                AiServiceClient.AiRagResult aiRes = aiServiceClient.parseRagResultNode(node.path("response"), strategy);
                                if (isCacheableResult(cacheEligible, aiRes)) {
                                    qaCache.put(cacheKey, aiRes);
                                }
                                CitationDto.QaAskResponse finalResp = finalizeAndPersistResponse(
                                        user, session, traceId, startNs, inputMask, gatewaySteps, aiRes, false
                                );
                                sendSseSafe(emitter, closed, Map.of("type", "done", "data", finalResp));
                            }
                        }
                );
                if (!closed.get()) {
                    emitter.complete();
                }
            } catch (Exception ex) {
                log.error("SSE streaming error [traceId={}]", traceId, ex);
                sendSseSafe(emitter, closed, Map.of("type", "error", "message", ex.getMessage() != null ? ex.getMessage() : "流式生成异常"));
                if (!closed.get()) {
                    emitter.complete();
                }
            } finally {
                TraceIdHolder.clear();
            }
        });

        return emitter;
    }

    private List<Map<String, Object>> buildGatewaySteps(UserPrincipal user, DesensitizeResult inputMask) {
        return List.of(
                Map.of(
                        "step", "JWT + RBAC 鉴权",
                        "status", "ok",
                        "detail", SecurityLevel.deptLabel(user.getDepartment()) + " · " + SecurityLevel.label(user.getClearanceLevel()),
                        "durationMs", 1
                ),
                Map.of(
                        "step", "PII 双端脱敏网关",
                        "status", inputMask.isDesensitized() ? "warn" : "ok",
                        "detail", inputMask.isDesensitized()
                                ? "已自动掩码敏感信息：" + String.join(", ", inputMask.getTypes())
                                : "未检出个人敏感信息",
                        "durationMs", 1
                )
        );
    }

    private boolean isCacheableResult(boolean cacheEligible, AiServiceClient.AiRagResult aiRes) {
        return cacheEligible
                && aiRes != null
                && !aiRes.refused()
                && "policy_qa".equals(aiRes.intent())
                && aiRes.answer() != null
                && !aiRes.answer().isBlank();
    }

    private CitationDto.QaAskResponse finalizeAndPersistResponse(
            UserPrincipal user,
            QaSession session,
            String traceId,
            long startNs,
            DesensitizeResult inputMask,
            List<Map<String, Object>> gatewaySteps,
            AiServiceClient.AiRagResult aiRes,
            boolean cacheHit
    ) {
        DesensitizeResult outputMask = piiDesensitizer.desensitize(aiRes.answer());
        int latencyMs = (int) ((System.nanoTime() - startNs) / 1_000_000L);
        boolean slowQuery = latencyMs >= SLOW_QUERY_THRESHOLD_MS;

        if (slowQuery) {
            log.warn("Slow RAG query detected [traceId={}, user={}, latencyMs={}ms, thinkingLevel={}, provider={}]",
                    traceId, user.getUsername(), latencyMs, aiRes.thinkingLevel(), aiRes.llmProvider());
        }

        List<Map<String, Object>> fullSteps = new ArrayList<>(gatewaySteps);
        if (cacheHit) {
            Object ver = qaCache.getStats().get("corpusVersion");
            fullSteps.add(Map.of(
                    "step", "RBAC 权限隔离缓存命中",
                    "status", "ok",
                    "detail", "命中权限域快照 (v" + ver + ")，跳过模型推理 · 0 Token 消耗",
                    "durationMs", Math.max(1, latencyMs)
            ));
        } else if (aiRes.pipelineSteps() != null) {
            fullSteps.addAll(aiRes.pipelineSteps());
        }

        Map<String, Object> effectiveUsage = aiRes.usage();
        int billedTokens = 0;
        if (cacheHit) {
            int savedTok = 0;
            if (aiRes.usage() != null && aiRes.usage().get("totalTokens") instanceof Number n) {
                savedTok = n.intValue();
            }
            Map<String, Object> zeroUsage = new LinkedHashMap<>();
            zeroUsage.put("promptTokens", 0);
            zeroUsage.put("completionTokens", 0);
            zeroUsage.put("reasoningTokens", 0);
            zeroUsage.put("totalTokens", 0);
            zeroUsage.put("estimatedCostCny", 0.0);
            zeroUsage.put("savedTokens", savedTok);
            effectiveUsage = zeroUsage;
        } else if (aiRes.usage() != null && aiRes.usage().get("totalTokens") instanceof Number n) {
            billedTokens = n.intValue();
        }

        CitationDto.QaAskResponse response = new CitationDto.QaAskResponse();
        response.setSessionId(session.getId());
        response.setTraceId(traceId);
        response.setIntent(aiRes.intent());
        response.setRewrittenQuery(aiRes.rewrittenQuery());
        response.setAnswer(outputMask.getMaskedText());
        response.setReasoningContent(aiRes.reasoningContent());
        response.setThinkingLevel(aiRes.thinkingLevel());
        response.setUsage(effectiveUsage);
        response.setRefused(aiRes.refused());
        response.setRefusalReason(aiRes.refusalReason());
        response.setDesensitized(inputMask.isDesensitized());
        response.setDesensitizeTypes(inputMask.getTypes());
        response.setQuestionMasked(inputMask.getMaskedText());
        response.setRetrievalStrategy(aiRes.retrievalStrategy());
        response.setLlmProvider(cacheHit ? "rbac_cache" : aiRes.llmProvider());
        response.setLatencyMs(latencyMs);
        response.setCacheHit(cacheHit);
        response.setSlowQuery(slowQuery);
        response.setAuthorizedPoolSize(aiRes.authorizedPoolSize());
        response.setMaxConfidence(aiRes.maxConfidence());
        response.setCitations(aiRes.citations());
        response.setPipelineSteps(fullSteps);

        QaMessage assistantMsg = new QaMessage();
        assistantMsg.setSessionId(session.getId());
        assistantMsg.setTraceId(traceId);
        assistantMsg.setRole("assistant");
        assistantMsg.setContent(outputMask.getMaskedText());
        assistantMsg.setMetaJson(toJsonSafe(response));
        assistantMsg.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(assistantMsg);
        response.setMessageId(assistantMsg.getId());

        if ("新合规会话".equals(session.getTitle())) {
            session.setTitle(abbreviateTitle(inputMask.getMaskedText()));
        }
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.updateById(session);

        QaAuditLog audit = new QaAuditLog();
        audit.setTraceId(traceId);
        audit.setUserId(user.getUserId());
        audit.setUsername(user.getUsername());
        audit.setDepartment(user.getDepartment());
        audit.setClearanceLevel(user.getClearanceLevel());
        audit.setQuestionMasked(inputMask.getMaskedText());
        audit.setDesensitized(inputMask.isDesensitized());
        audit.setDesensitizeTypes(String.join(",", inputMask.getTypes()));
        audit.setRetrievalStrategy(aiRes.retrievalStrategy());
        audit.setHitDocIds(aiRes.citations().stream()
                .map(c -> String.valueOf(c.getDocId()))
                .distinct()
                .collect(Collectors.joining(",")));
        audit.setHitCitationsJson(toCitationsSummaryJson(aiRes.citations()));
        audit.setRefused(aiRes.refused());
        audit.setRefusalReason(aiRes.refusalReason());
        audit.setLlmProvider(cacheHit ? "rbac_cache" : aiRes.llmProvider());
        audit.setLatencyMs(latencyMs);
        audit.setThinkingLevel(aiRes.thinkingLevel());
        audit.setTotalTokens(billedTokens);
        audit.setCacheHit(cacheHit);
        audit.setSlowQuery(slowQuery);
        audit.setCreatedAt(LocalDateTime.now());
        auditLogMapper.insert(audit);

        return response;
    }

    private void sendSseSafe(SseEmitter emitter, AtomicBoolean closed, Object payload) {
        if (closed.get()) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().data(objectMapper.writeValueAsString(payload)));
        } catch (Exception ex) {
            closed.set(true);
        }
    }

    private QaSession resolveOrCreateSession(UserPrincipal user, Long sessionId, String maskedQuestion) {
        if (sessionId != null) {
            QaSession existing = sessionMapper.selectById(sessionId);
            if (existing != null && existing.getUserId().equals(user.getUserId())) {
                return existing;
            }
        }
        LocalDateTime now = LocalDateTime.now();
        QaSession s = new QaSession();
        s.setUserId(user.getUserId());
        s.setTitle(abbreviateTitle(maskedQuestion));
        s.setCreatedAt(now);
        s.setUpdatedAt(now);
        sessionMapper.insert(s);
        return s;
    }

    private QaSession requireOwnedSession(UserPrincipal user, Long sessionId) {
        QaSession s = sessionMapper.selectById(sessionId);
        if (s == null || (!s.getUserId().equals(user.getUserId()) && !user.isAdmin())) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在或无权访问");
        }
        return s;
    }

    private List<Map<String, String>> loadRecentHistory(Long sessionId) {
        List<QaMessage> msgs = messageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getSessionId, sessionId)
                        .orderByDesc(QaMessage::getId)
                        .last("LIMIT 6")
        );
        List<Map<String, String>> history = new ArrayList<>();
        for (int i = msgs.size() - 1; i >= 0; i--) {
            QaMessage m = msgs.get(i);
            history.add(Map.of("role", m.getRole(), "content", m.getContent()));
        }
        return history;
    }

    private String abbreviateTitle(String text) {
        String clean = text.replaceAll("\\s+", " ").trim();
        return clean.length() <= 22 ? clean : clean.substring(0, 22) + "…";
    }

    private String toJsonSafe(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private Object parseMetaSafe(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception ex) {
            return null;
        }
    }

    private String toCitationsSummaryJson(List<CitationDto> citations) {
        try {
            var slim = citations.stream().map(c -> Map.of(
                    "docCode", c.getDocCode() != null ? c.getDocCode() : "",
                    "docTitle", c.getDocTitle() != null ? c.getDocTitle() : "",
                    "articleNo", c.getArticleNo() != null ? c.getArticleNo() : "",
                    "score", c.getScore() != null ? c.getScore() : 0.0
            )).toList();
            return objectMapper.writeValueAsString(slim);
        } catch (Exception ex) {
            return "[]";
        }
    }
}
