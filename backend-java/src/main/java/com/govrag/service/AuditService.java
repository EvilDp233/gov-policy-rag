package com.govrag.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.govrag.entity.QaAuditLog;
import com.govrag.mapper.QaAuditLogMapper;
import com.govrag.security.SecurityLevel;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuditService {

    private final QaAuditLogMapper auditLogMapper;

    public AuditService(QaAuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    public Map<String, Object> queryLogs(
            int page,
            int size,
            String username,
            Boolean refused,
            Boolean desensitized,
            String keyword
    ) {
        LambdaQueryWrapper<QaAuditLog> wrapper = buildFilter(username, refused, desensitized, keyword);
        wrapper.orderByDesc(QaAuditLog::getCreatedAt, QaAuditLog::getId);
        List<QaAuditLog> all = auditLogMapper.selectList(wrapper);

        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, size));
        int from = Math.min((safePage - 1) * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());

        List<Map<String, Object>> records = all.subList(from, to).stream().map(this::toMap).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", all.size());
        result.put("page", safePage);
        result.put("size", safeSize);
        result.put("records", records);
        return result;
    }

    public Map<String, Object> getStats() {
        List<QaAuditLog> all = auditLogMapper.selectList(null);
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        long total = all.size();
        long todayCount = all.stream().filter(l -> l.getCreatedAt() != null && !l.getCreatedAt().isBefore(todayStart)).count();
        long desensitizedCount = all.stream().filter(l -> Boolean.TRUE.equals(l.getDesensitized())).count();
        long refusedCount = all.stream().filter(l -> Boolean.TRUE.equals(l.getRefused())).count();
        long feedbackUp = all.stream().filter(l -> "UP".equalsIgnoreCase(l.getFeedback())).count();
        long feedbackDown = all.stream().filter(l -> "DOWN".equalsIgnoreCase(l.getFeedback())).count();
        long totalTokens = all.stream().mapToLong(l -> l.getTotalTokens() != null ? l.getTotalTokens() : 0L).sum();
        long cacheHitCount = all.stream().filter(l -> Boolean.TRUE.equals(l.getCacheHit())).count();
        long slowQueryCount = all.stream().filter(l -> Boolean.TRUE.equals(l.getSlowQuery())).count();
        double avgLatency = all.stream().mapToInt(l -> l.getLatencyMs() != null ? l.getLatencyMs() : 0).average().orElse(0.0);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalQueries", total);
        stats.put("todayQueries", todayCount);
        stats.put("desensitizedCount", desensitizedCount);
        stats.put("refusedCount", refusedCount);
        stats.put("feedbackUpCount", feedbackUp);
        stats.put("feedbackDownCount", feedbackDown);
        stats.put("totalTokens", totalTokens);
        stats.put("cacheHitCount", cacheHitCount);
        stats.put("slowQueryCount", slowQueryCount);
        stats.put("avgLatencyMs", Math.round(avgLatency));
        return stats;
    }

    public byte[] exportCsv(String username, Boolean refused, Boolean desensitized, String keyword) {
        LambdaQueryWrapper<QaAuditLog> wrapper = buildFilter(username, refused, desensitized, keyword);
        wrapper.orderByDesc(QaAuditLog::getCreatedAt);
        List<QaAuditLog> logs = auditLogMapper.selectList(wrapper);

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM 确保 Excel 打开中文无乱码
        sb.append("TraceId,时间,账号,部门,密级,脱敏提问,触发脱敏,脱敏类型,检索策略,是否拒答,拒答原因,模型通道,耗时(ms),缓存命中,慢查询\n");
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        for (QaAuditLog l : logs) {
            sb.append(csv(l.getTraceId())).append(',')
                    .append(csv(l.getCreatedAt() != null ? l.getCreatedAt().format(fmt) : "")).append(',')
                    .append(csv(l.getUsername())).append(',')
                    .append(csv(SecurityLevel.deptLabel(l.getDepartment()))).append(',')
                    .append(csv(SecurityLevel.code(l.getClearanceLevel() != null ? l.getClearanceLevel() : 1))).append(',')
                    .append(csv(l.getQuestionMasked())).append(',')
                    .append(Boolean.TRUE.equals(l.getDesensitized()) ? "是" : "否").append(',')
                    .append(csv(l.getDesensitizeTypes())).append(',')
                    .append(csv(l.getRetrievalStrategy())).append(',')
                    .append(Boolean.TRUE.equals(l.getRefused()) ? "是" : "否").append(',')
                    .append(csv(l.getRefusalReason())).append(',')
                    .append(csv(l.getLlmProvider())).append(',')
                    .append(l.getLatencyMs() != null ? l.getLatencyMs() : 0).append(',')
                    .append(Boolean.TRUE.equals(l.getCacheHit()) ? "是" : "否").append(',')
                    .append(Boolean.TRUE.equals(l.getSlowQuery()) ? "是" : "否")
                    .append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private LambdaQueryWrapper<QaAuditLog> buildFilter(String username, Boolean refused, Boolean desensitized, String keyword) {
        LambdaQueryWrapper<QaAuditLog> wrapper = new LambdaQueryWrapper<>();
        if (username != null && !username.isBlank()) {
            wrapper.eq(QaAuditLog::getUsername, username.trim());
        }
        if (refused != null) {
            wrapper.eq(QaAuditLog::getRefused, refused);
        }
        if (desensitized != null) {
            wrapper.eq(QaAuditLog::getDesensitized, desensitized);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(QaAuditLog::getQuestionMasked, kw).or().like(QaAuditLog::getTraceId, kw));
        }
        return wrapper;
    }

    private Map<String, Object> toMap(QaAuditLog l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", l.getId());
        m.put("traceId", l.getTraceId());
        m.put("username", l.getUsername());
        m.put("department", l.getDepartment());
        m.put("departmentLabel", SecurityLevel.deptLabel(l.getDepartment()));
        m.put("clearanceLevel", l.getClearanceLevel());
        m.put("clearanceLabel", SecurityLevel.label(l.getClearanceLevel() != null ? l.getClearanceLevel() : 1));
        m.put("questionMasked", l.getQuestionMasked());
        m.put("desensitized", l.getDesensitized());
        m.put("desensitizeTypes", l.getDesensitizeTypes());
        m.put("retrievalStrategy", l.getRetrievalStrategy());
        m.put("hitDocIds", l.getHitDocIds());
        m.put("hitCitationsJson", l.getHitCitationsJson());
        m.put("refused", l.getRefused());
        m.put("refusalReason", l.getRefusalReason());
        m.put("llmProvider", l.getLlmProvider());
        m.put("latencyMs", l.getLatencyMs());
        m.put("feedback", l.getFeedback());
        m.put("feedbackNote", l.getFeedbackNote());
        m.put("thinkingLevel", l.getThinkingLevel());
        m.put("totalTokens", l.getTotalTokens() != null ? l.getTotalTokens() : 0);
        m.put("cacheHit", Boolean.TRUE.equals(l.getCacheHit()));
        m.put("slowQuery", Boolean.TRUE.equals(l.getSlowQuery()));
        m.put("createdAt", l.getCreatedAt());
        return m;
    }

    private String csv(String v) {
        if (v == null) {
            return "\"\"";
        }
        return "\"" + v.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ") + "\"";
    }
}
