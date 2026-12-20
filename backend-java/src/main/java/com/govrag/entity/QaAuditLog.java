package com.govrag.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("qa_audit_log")
public class QaAuditLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String traceId;
    private Long userId;
    private String username;
    private String department;
    private Integer clearanceLevel;
    private String questionMasked;
    private Boolean desensitized;
    private String desensitizeTypes;
    private String retrievalStrategy;
    private String hitDocIds;
    private String hitCitationsJson;
    private Boolean refused;
    private String refusalReason;
    private String llmProvider;
    private Integer latencyMs;
    private String feedback;
    private String feedbackNote;
    private String thinkingLevel;
    private Integer totalTokens;
    private Boolean cacheHit;
    private Boolean slowQuery;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTraceId() { return traceId; }
    public void setTraceId(String traceId) { this.traceId = traceId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public Integer getClearanceLevel() { return clearanceLevel; }
    public void setClearanceLevel(Integer clearanceLevel) { this.clearanceLevel = clearanceLevel; }
    public String getQuestionMasked() { return questionMasked; }
    public void setQuestionMasked(String questionMasked) { this.questionMasked = questionMasked; }
    public Boolean getDesensitized() { return desensitized; }
    public void setDesensitized(Boolean desensitized) { this.desensitized = desensitized; }
    public String getDesensitizeTypes() { return desensitizeTypes; }
    public void setDesensitizeTypes(String desensitizeTypes) { this.desensitizeTypes = desensitizeTypes; }
    public String getRetrievalStrategy() { return retrievalStrategy; }
    public void setRetrievalStrategy(String retrievalStrategy) { this.retrievalStrategy = retrievalStrategy; }
    public String getHitDocIds() { return hitDocIds; }
    public void setHitDocIds(String hitDocIds) { this.hitDocIds = hitDocIds; }
    public String getHitCitationsJson() { return hitCitationsJson; }
    public void setHitCitationsJson(String hitCitationsJson) { this.hitCitationsJson = hitCitationsJson; }
    public Boolean getRefused() { return refused; }
    public void setRefused(Boolean refused) { this.refused = refused; }
    public String getRefusalReason() { return refusalReason; }
    public void setRefusalReason(String refusalReason) { this.refusalReason = refusalReason; }
    public String getLlmProvider() { return llmProvider; }
    public void setLlmProvider(String llmProvider) { this.llmProvider = llmProvider; }
    public Integer getLatencyMs() { return latencyMs; }
    public void setLatencyMs(Integer latencyMs) { this.latencyMs = latencyMs; }
    public String getFeedback() { return feedback; }
    public void setFeedback(String feedback) { this.feedback = feedback; }
    public String getFeedbackNote() { return feedbackNote; }
    public void setFeedbackNote(String feedbackNote) { this.feedbackNote = feedbackNote; }
    public String getThinkingLevel() { return thinkingLevel; }
    public void setThinkingLevel(String thinkingLevel) { this.thinkingLevel = thinkingLevel; }
    public Integer getTotalTokens() { return totalTokens; }
    public void setTotalTokens(Integer totalTokens) { this.totalTokens = totalTokens; }
    public Boolean getCacheHit() { return cacheHit; }
    public void setCacheHit(Boolean cacheHit) { this.cacheHit = cacheHit; }
    public Boolean getSlowQuery() { return slowQuery; }
    public void setSlowQuery(Boolean slowQuery) { this.slowQuery = slowQuery; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
