package com.govrag.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.govrag.client.AiServiceClient;
import com.govrag.common.BizException;
import com.govrag.common.ErrorCode;
import com.govrag.common.TraceIdHolder;
import com.govrag.desensitize.DesensitizeResult;
import com.govrag.desensitize.PiiDesensitizer;
import com.govrag.dto.CitationDto;
import com.govrag.dto.QaAskRequest;
import com.govrag.entity.QaAuditLog;
import com.govrag.mapper.QaAuditLogMapper;
import com.govrag.ratelimit.RateLimiterService;
import com.govrag.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class QaService {

    private static final Set<String> VALID_STRATEGIES = Set.of("hybrid_rerank", "vector_only", "bm25_only");

    private final PiiDesensitizer piiDesensitizer;
    private final RateLimiterService rateLimiterService;
    private final AiServiceClient aiServiceClient;
    private final QaAuditLogMapper auditLogMapper;
    private final ObjectMapper objectMapper;
    private final int maxRequestsPerMinute;

    public QaService(
            PiiDesensitizer piiDesensitizer,
            RateLimiterService rateLimiterService,
            AiServiceClient aiServiceClient,
            QaAuditLogMapper auditLogMapper,
            ObjectMapper objectMapper,
            @Value("${govrag.rate-limit.qa-requests-per-minute:30}") int maxRequestsPerMinute
    ) {
        this.piiDesensitizer = piiDesensitizer;
        this.rateLimiterService = rateLimiterService;
        this.aiServiceClient = aiServiceClient;
        this.auditLogMapper = auditLogMapper;
        this.objectMapper = objectMapper;
        this.maxRequestsPerMinute = maxRequestsPerMinute;
    }

    public CitationDto.QaAskResponse ask(UserPrincipal user, QaAskRequest req) {
        long startNs = System.nanoTime();
        String traceId = TraceIdHolder.getOrGenerate();

        // 1. 用户级频率限流
        if (!rateLimiterService.tryAcquire("qa:user:" + user.getUserId(), maxRequestsPerMinute)) {
            throw new BizException(ErrorCode.RATE_LIMITED, "提问频率超过限制（每分钟最多 " + maxRequestsPerMinute + " 次）");
        }

        // 2. 校验检索策略
        String strategy = (req.getStrategy() != null && VALID_STRATEGIES.contains(req.getStrategy()))
                ? req.getStrategy()
                : "hybrid_rerank";
        int topK = req.getTopK() != null ? req.getTopK() : 5;

        // 3. 输入端敏感信息（PII）脱敏——敏感明文绝不送往 AI 微服务和日志库
        DesensitizeResult inputMask = piiDesensitizer.desensitize(req.getQuestion().trim());

        // 4. 调用 Python AI 微服务（强制透传服务端解析的 JWT 权限上下文）
        AiServiceClient.AiRagResult aiRes = aiServiceClient.queryRag(
                inputMask.getMaskedText(), user, strategy, topK, traceId
        );

        // 5. 输出端二次脱敏校验
        DesensitizeResult outputMask = piiDesensitizer.desensitize(aiRes.answer());
        int latencyMs = (int) ((System.nanoTime() - startNs) / 1_000_000L);

        // 6. 写入全链路审计日志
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
        audit.setLlmProvider(aiRes.llmProvider());
        audit.setLatencyMs(latencyMs);
        audit.setCreatedAt(LocalDateTime.now());
        auditLogMapper.insert(audit);

        // 7. 组装返回
        CitationDto.QaAskResponse response = new CitationDto.QaAskResponse();
        response.setTraceId(traceId);
        response.setAnswer(outputMask.getMaskedText());
        response.setRefused(aiRes.refused());
        response.setRefusalReason(aiRes.refusalReason());
        response.setDesensitized(inputMask.isDesensitized());
        response.setDesensitizeTypes(inputMask.getTypes());
        response.setQuestionMasked(inputMask.getMaskedText());
        response.setRetrievalStrategy(aiRes.retrievalStrategy());
        response.setLlmProvider(aiRes.llmProvider());
        response.setLatencyMs(latencyMs);
        response.setCitations(aiRes.citations());
        return response;
    }

    private String toCitationsSummaryJson(List<CitationDto> citations) {
        try {
            var slim = citations.stream().map(c -> java.util.Map.of(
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
