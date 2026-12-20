package com.govrag.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.govrag.cache.PermissionScopedQaCache;
import com.govrag.client.AiServiceClient;
import com.govrag.entity.PolicyDocument;
import com.govrag.entity.QaAuditLog;
import com.govrag.entity.QaSession;
import com.govrag.mapper.PolicyDocumentMapper;
import com.govrag.mapper.QaAuditLogMapper;
import com.govrag.mapper.QaSessionMapper;
import com.govrag.security.SecurityLevel;
import com.govrag.security.UserPrincipal;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private final PolicyDocumentMapper documentMapper;
    private final QaAuditLogMapper auditLogMapper;
    private final QaSessionMapper sessionMapper;
    private final AiServiceClient aiServiceClient;
    private final PermissionScopedQaCache qaCache;

    public DashboardService(
            PolicyDocumentMapper documentMapper,
            QaAuditLogMapper auditLogMapper,
            QaSessionMapper sessionMapper,
            AiServiceClient aiServiceClient,
            PermissionScopedQaCache qaCache
    ) {
        this.documentMapper = documentMapper;
        this.auditLogMapper = auditLogMapper;
        this.sessionMapper = sessionMapper;
        this.aiServiceClient = aiServiceClient;
        this.qaCache = qaCache;
    }

    public Map<String, Object> getOverview(UserPrincipal user) {
        List<PolicyDocument> allDocs = documentMapper.selectList(null);
        List<PolicyDocument> visibleDocs = allDocs.stream()
                .filter(d -> user.canAccessDocument(d.getDepartment(), d.getSecurityLevel()))
                .toList();

        long activeVisibleDocs = visibleDocs.stream().filter(d -> "ACTIVE".equalsIgnoreCase(d.getStatus())).count();
        int visibleChunks = visibleDocs.stream()
                .filter(d -> "ACTIVE".equalsIgnoreCase(d.getStatus()))
                .mapToInt(d -> d.getChunkCount() != null ? d.getChunkCount() : 0)
                .sum();

        // 管理员看全局统计，普通角色看个人统计（严格遵循数据最小可见原则）
        LambdaQueryWrapper<QaAuditLog> logQuery = new LambdaQueryWrapper<>();
        if (!user.isAdmin()) {
            logQuery.eq(QaAuditLog::getUserId, user.getUserId());
        }
        List<QaAuditLog> logs = auditLogMapper.selectList(logQuery);

        long totalQueries = logs.size();
        long desensitizedCount = logs.stream().filter(l -> Boolean.TRUE.equals(l.getDesensitized())).count();
        long refusedCount = logs.stream().filter(l -> Boolean.TRUE.equals(l.getRefused())).count();
        long upCount = logs.stream().filter(l -> "UP".equalsIgnoreCase(l.getFeedback())).count();
        long downCount = logs.stream().filter(l -> "DOWN".equalsIgnoreCase(l.getFeedback())).count();
        long totalTokens = logs.stream().mapToLong(l -> l.getTotalTokens() != null ? l.getTotalTokens() : 0L).sum();
        long cacheHitCount = logs.stream().filter(l -> Boolean.TRUE.equals(l.getCacheHit())).count();
        long slowQueryCount = logs.stream().filter(l -> Boolean.TRUE.equals(l.getSlowQuery())).count();
        long avgLatency = Math.round(logs.stream().mapToInt(l -> l.getLatencyMs() != null ? l.getLatencyMs() : 0).average().orElse(0.0));

        // 密级分布（按可见文档统计）
        Map<Integer, Long> levelCounts = visibleDocs.stream()
                .collect(Collectors.groupingBy(PolicyDocument::getSecurityLevel, Collectors.counting()));
        List<Map<String, Object>> securityDist = List.of(
                Map.of("name", "公开 (PUBLIC)", "value", levelCounts.getOrDefault(1, 0L)),
                Map.of("name", "内部 (INTERNAL)", "value", levelCounts.getOrDefault(2, 0L)),
                Map.of("name", "机密 (CONFIDENTIAL)", "value", levelCounts.getOrDefault(3, 0L))
        );

        // 近 7 天问答与拦截趋势
        DateTimeFormatter mdFmt = DateTimeFormatter.ofPattern("MM-dd");
        LocalDate today = LocalDate.now();
        List<String> trendDates = new ArrayList<>();
        List<Long> trendTotal = new ArrayList<>();
        List<Long> trendRefused = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            trendDates.add(day.format(mdFmt));
            long dayTotal = logs.stream()
                    .filter(l -> l.getCreatedAt() != null && l.getCreatedAt().toLocalDate().equals(day))
                    .count();
            long dayRef = logs.stream()
                    .filter(l -> l.getCreatedAt() != null && l.getCreatedAt().toLocalDate().equals(day) && Boolean.TRUE.equals(l.getRefused()))
                    .count();
            trendTotal.add(dayTotal);
            trendRefused.add(dayRef);
        }

        // 最近会话
        List<QaSession> recentSessions = sessionMapper.selectList(
                new LambdaQueryWrapper<QaSession>()
                        .eq(QaSession::getUserId, user.getUserId())
                        .orderByDesc(QaSession::getUpdatedAt)
                        .last("LIMIT 5")
        );

        // 可见制度摘要卡片
        List<Map<String, Object>> docCards = visibleDocs.stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("docCode", d.getDocCode());
            m.put("title", d.getTitle());
            m.put("departmentLabel", SecurityLevel.deptLabel(d.getDepartment()));
            m.put("securityLevel", d.getSecurityLevel());
            m.put("securityCode", SecurityLevel.code(d.getSecurityLevel()));
            m.put("chunkCount", d.getChunkCount());
            m.put("status", d.getStatus());
            return m;
        }).toList();

        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("visibleDocCount", activeVisibleDocs);
        kpis.put("totalDocCount", allDocs.size());
        kpis.put("visibleChunkCount", visibleChunks);
        kpis.put("totalQueries", totalQueries);
        kpis.put("desensitizedCount", desensitizedCount);
        kpis.put("refusedCount", refusedCount);
        kpis.put("avgLatencyMs", avgLatency);
        kpis.put("feedbackUp", upCount);
        kpis.put("feedbackDown", downCount);
        kpis.put("totalTokens", totalTokens);
        kpis.put("cacheHitCount", cacheHitCount);
        kpis.put("slowQueryCount", slowQueryCount);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("scope", user.isAdmin() ? "GLOBAL" : "PERSONAL");
        res.put("kpis", kpis);
        res.put("cacheStats", qaCache.getStats());
        res.put("securityDistribution", securityDist);
        res.put("trend", Map.of("dates", trendDates, "total", trendTotal, "refused", trendRefused));
        res.put("visibleDocuments", docCards);
        res.put("recentSessions", recentSessions.stream().map(s -> Map.of(
                "id", s.getId(),
                "title", s.getTitle(),
                "updatedAt", s.getUpdatedAt()
        )).toList());
        res.put("aiHealth", aiServiceClient.health());
        return res;
    }
}
