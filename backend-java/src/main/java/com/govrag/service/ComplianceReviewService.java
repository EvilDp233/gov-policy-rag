package com.govrag.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.govrag.client.AiServiceClient;
import com.govrag.common.BizException;
import com.govrag.common.ErrorCode;
import com.govrag.common.TraceIdHolder;
import com.govrag.desensitize.DesensitizeResult;
import com.govrag.desensitize.PiiDesensitizer;
import com.govrag.entity.ComplianceReview;
import com.govrag.mapper.ComplianceReviewMapper;
import com.govrag.security.SecurityLevel;
import com.govrag.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ComplianceReviewService {

    private final AiServiceClient aiServiceClient;
    private final PiiDesensitizer piiDesensitizer;
    private final ComplianceReviewMapper reviewMapper;
    private final ObjectMapper objectMapper;

    public ComplianceReviewService(
            AiServiceClient aiServiceClient,
            PiiDesensitizer piiDesensitizer,
            ComplianceReviewMapper reviewMapper,
            ObjectMapper objectMapper
    ) {
        this.aiServiceClient = aiServiceClient;
        this.piiDesensitizer = piiDesensitizer;
        this.reviewMapper = reviewMapper;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> analyze(
            UserPrincipal user,
            String title,
            String docType,
            String contentText,
            MultipartFile file,
            String thinkingLevel
    ) {
        if (title == null || title.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "待审文件名称不能为空");
        }
        String fileFormat = "txt";
        String fileBase64 = null;
        String textToSend = contentText;

        if (file != null && !file.isEmpty()) {
            String fname = file.getOriginalFilename() != null ? file.getOriginalFilename() : "contract.txt";
            int dot = fname.lastIndexOf('.');
            fileFormat = (dot >= 0 && dot < fname.length() - 1) ? fname.substring(dot + 1).toLowerCase() : "txt";
            try {
                byte[] bytes = file.getBytes();
                if ("txt".equals(fileFormat) || "md".equals(fileFormat)) {
                    textToSend = new String(bytes, StandardCharsets.UTF_8);
                } else {
                    fileBase64 = Base64.getEncoder().encodeToString(bytes);
                    textToSend = null;
                }
            } catch (Exception ex) {
                throw new BizException(ErrorCode.BAD_REQUEST, "读取待审文件失败：" + ex.getMessage());
            }
        }

        if ((textToSend == null || textToSend.isBlank()) && fileBase64 == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请上传合同/采购文件或粘贴待审正文");
        }

        // 对纯文本执行输入 PII 脱敏，防止合同中的个人手机号/身份证进入外部大模型
        DesensitizeResult maskedInput = textToSend != null
                ? piiDesensitizer.desensitize(textToSend.trim())
                : new DesensitizeResult("", false, List.of());

        long startNs = System.nanoTime();
        String traceId = TraceIdHolder.getOrGenerate();
        JsonNode aiNode = aiServiceClient.analyzeComplianceReview(
                title.trim(),
                (docType != null && !docType.isBlank()) ? docType.trim() : "采购合同",
                textToSend != null ? maskedInput.getMaskedText() : null,
                fileBase64,
                fileFormat,
                user,
                thinkingLevel
        );
        int latencyMs = (int) ((System.nanoTime() - startNs) / 1_000_000L);

        String extractedMasked = piiDesensitizer.desensitize(aiNode.path("extracted_text").asText(maskedInput.getMaskedText())).getMaskedText();

        ComplianceReview entity = new ComplianceReview();
        entity.setTraceId(traceId);
        entity.setUserId(user.getUserId());
        entity.setUsername(user.getUsername());
        entity.setDepartment(user.getDepartment());
        entity.setTitle(title.trim());
        entity.setDocType(aiNode.path("doc_type").asText("采购合同"));
        entity.setDetectedAmountWan(aiNode.path("detected_amount_wan").isNumber() ? aiNode.path("detected_amount_wan").asDouble() : null);
        entity.setComplianceScore(aiNode.path("compliance_score").asInt(100));
        entity.setOverallRiskLevel(aiNode.path("overall_risk_level").asText("LOW"));
        entity.setHighRiskCount(aiNode.path("high_risk_count").asInt(0));
        entity.setMediumRiskCount(aiNode.path("medium_risk_count").asInt(0));
        entity.setLowRiskCount(aiNode.path("low_risk_count").asInt(0));
        entity.setSummary(aiNode.path("summary").asText(""));
        entity.setContentMasked(extractedMasked);
        entity.setResultJson(aiNode.toString());
        entity.setLlmProvider(aiNode.path("llm_provider").asText("rule_engine_only"));
        entity.setLatencyMs(latencyMs);
        entity.setCreatedAt(LocalDateTime.now());
        reviewMapper.insert(entity);

        return toDetailMap(entity);
    }

    public List<Map<String, Object>> listReviews(UserPrincipal user) {
        LambdaQueryWrapper<ComplianceReview> qw = new LambdaQueryWrapper<>();
        if (!user.isAdmin()) {
            qw.eq(ComplianceReview::getUserId, user.getUserId());
        }
        qw.orderByDesc(ComplianceReview::getCreatedAt, ComplianceReview::getId);
        return reviewMapper.selectList(qw).stream().map(this::toSummaryMap).toList();
    }

    public Map<String, Object> getReviewDetail(UserPrincipal user, Long id) {
        ComplianceReview r = requireAccessible(user, id);
        return toDetailMap(r);
    }

    public void deleteReview(UserPrincipal user, Long id) {
        ComplianceReview r = requireAccessible(user, id);
        reviewMapper.deleteById(r.getId());
    }

    public byte[] exportHtmlReport(UserPrincipal user, Long id) {
        ComplianceReview r = requireAccessible(user, id);
        Map<String, Object> detail = toDetailMap(r);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> findings = (List<Map<String, Object>>) detail.getOrDefault("findings", List.of());

        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html lang='zh-CN'><head><meta charset='UTF-8'/>")
                .append("<title>合规审查报告 - ").append(esc(r.getTitle())).append("</title>")
                .append("<style>body{font-family:'Microsoft YaHei',sans-serif;max-width:920px;margin:28px auto;padding:0 20px;color:#1e293b;line-height:1.7;}")
                .append("h1{color:#0f254b;border-bottom:2px solid #1d4ed8;padding-bottom:10px;}")
                .append(".meta{background:#f8fafc;border:1px solid #e2e8f0;border-radius:8px;padding:14px 18px;margin:16px 0;font-size:13.5px;}")
                .append(".card{border:1px solid #e2e8f0;border-left:4px solid #2563eb;border-radius:8px;padding:14px 16px;margin:12px 0;}")
                .append(".HIGH{border-left-color:#dc2626;background:#fef2f2;}.MEDIUM{border-left-color:#d97706;background:#fffbeb;}.LOW{border-left-color:#059669;background:#ecfdf5;}")
                .append(".badge{display:inline-block;padding:2px 8px;border-radius:4px;font-size:12px;font-weight:700;margin-right:8px;background:#fff;border:1px solid #cbd5e1;}")
                .append("</style></head><body>");
        sb.append("<h1>GovPolicyRAG 政企合同与采购合规审查报告</h1>");
        sb.append("<div class='meta'>")
                .append("<strong>待审文件：</strong>").append(esc(r.getTitle())).append("（").append(esc(r.getDocType())).append("）<br/>")
                .append("<strong>审查人 / 部门：</strong>").append(esc(r.getUsername())).append(" / ").append(esc(SecurityLevel.deptLabel(r.getDepartment()))).append("<br/>")
                .append("<strong>审查时间 / TraceId：</strong>").append(r.getCreatedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append(" · ").append(esc(r.getTraceId())).append("<br/>")
                .append("<strong>综合合规得分：</strong>").append(r.getComplianceScore()).append(" 分（整体风险：").append(esc(r.getOverallRiskLevel()))
                .append(" ｜ 高风险 ").append(r.getHighRiskCount()).append(" 项 · 中风险 ").append(r.getMediumRiskCount()).append(" 项 · 低风险 ").append(r.getLowRiskCount()).append(" 项）<br/>")
                .append("<strong>审查结论：</strong>").append(esc(r.getSummary()))
                .append("</div>");
        sb.append("<h2>一、风险点清单与修改建议</h2>");
        for (Map<String, Object> f : findings) {
            String sev = String.valueOf(f.getOrDefault("severity", "MEDIUM"));
            String src = "RULE_ENGINE".equals(String.valueOf(f.get("source"))) ? "确定性硬规则" : "AI 语义审查";
            sb.append("<div class='card ").append(esc(sev)).append("'>")
                    .append("<div><span class='badge'>").append(esc(sev)).append("</span><span class='badge'>").append(esc(src)).append("</span><strong>")
                    .append(esc(String.valueOf(f.getOrDefault("title", "")))).append("</strong></div>")
                    .append("<p><strong>风险类别：</strong>").append(esc(String.valueOf(f.getOrDefault("category", "")))).append("</p>")
                    .append("<p><strong>原文定位：</strong>").append(esc(String.valueOf(f.getOrDefault("evidence", "")))).append("</p>")
                    .append("<p><strong>制度依据：</strong>").append(esc(String.valueOf(f.getOrDefault("policy_ref", "")))).append("</p>")
                    .append("<p><strong>修改建议：</strong>").append(esc(String.valueOf(f.getOrDefault("suggestion", "")))).append("</p>")
                    .append("</div>");
        }
        sb.append("<h2>二、脱敏待审原文快照</h2><pre style='white-space:pre-wrap;background:#f8fafc;padding:14px;border-radius:8px;border:1px solid #e2e8f0;'>")
                .append(esc(r.getContentMasked())).append("</pre></body></html>");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private ComplianceReview requireAccessible(UserPrincipal user, Long id) {
        ComplianceReview r = reviewMapper.selectById(id);
        if (r == null || (!user.isAdmin() && !r.getUserId().equals(user.getUserId()))) {
            throw new BizException(ErrorCode.NOT_FOUND, "审查记录不存在或无权查看");
        }
        return r;
    }

    private Map<String, Object> toSummaryMap(ComplianceReview r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("traceId", r.getTraceId());
        m.put("username", r.getUsername());
        m.put("departmentLabel", SecurityLevel.deptLabel(r.getDepartment()));
        m.put("title", r.getTitle());
        m.put("docType", r.getDocType());
        m.put("detectedAmountWan", r.getDetectedAmountWan());
        m.put("complianceScore", r.getComplianceScore());
        m.put("overallRiskLevel", r.getOverallRiskLevel());
        m.put("highRiskCount", r.getHighRiskCount());
        m.put("mediumRiskCount", r.getMediumRiskCount());
        m.put("lowRiskCount", r.getLowRiskCount());
        m.put("summary", r.getSummary());
        m.put("llmProvider", r.getLlmProvider());
        m.put("latencyMs", r.getLatencyMs());
        m.put("createdAt", r.getCreatedAt());
        return m;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> toDetailMap(ComplianceReview r) {
        Map<String, Object> m = toSummaryMap(r);
        m.put("contentMasked", r.getContentMasked());
        try {
            Map<String, Object> parsed = objectMapper.readValue(r.getResultJson(), Map.class);
            m.put("findings", parsed.getOrDefault("findings", List.of()));
            m.put("matchedCitations", parsed.getOrDefault("matched_citations", List.of()));
            m.put("usage", parsed.get("usage"));
        } catch (Exception ex) {
            m.put("findings", List.of());
            m.put("matchedCitations", List.of());
        }
        return m;
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
