package com.govrag.dto;

import java.util.List;
import java.util.Map;

public class CitationDto {
    private String chunkId;
    private Long docId;
    private String docCode;
    private String docTitle;
    private String department;
    private Integer securityLevel;
    private String chapter;
    private String articleNo;
    private String snippet;
    private Double score;

    public String getChunkId() { return chunkId; }
    public void setChunkId(String chunkId) { this.chunkId = chunkId; }
    public Long getDocId() { return docId; }
    public void setDocId(Long docId) { this.docId = docId; }
    public String getDocCode() { return docCode; }
    public void setDocCode(String docCode) { this.docCode = docCode; }
    public String getDocTitle() { return docTitle; }
    public void setDocTitle(String docTitle) { this.docTitle = docTitle; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public Integer getSecurityLevel() { return securityLevel; }
    public void setSecurityLevel(Integer securityLevel) { this.securityLevel = securityLevel; }
    public String getChapter() { return chapter; }
    public void setChapter(String chapter) { this.chapter = chapter; }
    public String getArticleNo() { return articleNo; }
    public void setArticleNo(String articleNo) { this.articleNo = articleNo; }
    public String getSnippet() { return snippet; }
    public void setSnippet(String snippet) { this.snippet = snippet; }
    public Double getScore() { return score; }
    public void setScore(Double score) { this.score = score; }

    public static class QaAskResponse {
        private Long sessionId;
        private Long messageId;
        private String traceId;
        private String intent;
        private String rewrittenQuery;
        private String answer;
        private String reasoningContent;
        private String thinkingLevel;
        private Map<String, Object> usage;
        private boolean refused;
        private String refusalReason;
        private boolean desensitized;
        private List<String> desensitizeTypes;
        private String questionMasked;
        private String retrievalStrategy;
        private String llmProvider;
        private int latencyMs;
        private boolean cacheHit;
        private boolean slowQuery;
        private int authorizedPoolSize;
        private double maxConfidence;
        private List<CitationDto> citations;
        private List<Map<String, Object>> pipelineSteps;

        public Long getSessionId() { return sessionId; }
        public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
        public Long getMessageId() { return messageId; }
        public void setMessageId(Long messageId) { this.messageId = messageId; }
        public String getTraceId() { return traceId; }
        public void setTraceId(String traceId) { this.traceId = traceId; }
        public String getIntent() { return intent; }
        public void setIntent(String intent) { this.intent = intent; }
        public String getRewrittenQuery() { return rewrittenQuery; }
        public void setRewrittenQuery(String rewrittenQuery) { this.rewrittenQuery = rewrittenQuery; }
        public String getAnswer() { return answer; }
        public void setAnswer(String answer) { this.answer = answer; }
        public String getReasoningContent() { return reasoningContent; }
        public void setReasoningContent(String reasoningContent) { this.reasoningContent = reasoningContent; }
        public String getThinkingLevel() { return thinkingLevel; }
        public void setThinkingLevel(String thinkingLevel) { this.thinkingLevel = thinkingLevel; }
        public Map<String, Object> getUsage() { return usage; }
        public void setUsage(Map<String, Object> usage) { this.usage = usage; }
        public boolean isRefused() { return refused; }
        public void setRefused(boolean refused) { this.refused = refused; }
        public String getRefusalReason() { return refusalReason; }
        public void setRefusalReason(String refusalReason) { this.refusalReason = refusalReason; }
        public boolean isDesensitized() { return desensitized; }
        public void setDesensitized(boolean desensitized) { this.desensitized = desensitized; }
        public List<String> getDesensitizeTypes() { return desensitizeTypes; }
        public void setDesensitizeTypes(List<String> desensitizeTypes) { this.desensitizeTypes = desensitizeTypes; }
        public String getQuestionMasked() { return questionMasked; }
        public void setQuestionMasked(String questionMasked) { this.questionMasked = questionMasked; }
        public String getRetrievalStrategy() { return retrievalStrategy; }
        public void setRetrievalStrategy(String retrievalStrategy) { this.retrievalStrategy = retrievalStrategy; }
        public String getLlmProvider() { return llmProvider; }
        public void setLlmProvider(String llmProvider) { this.llmProvider = llmProvider; }
        public int getLatencyMs() { return latencyMs; }
        public void setLatencyMs(int latencyMs) { this.latencyMs = latencyMs; }
        public boolean isCacheHit() { return cacheHit; }
        public void setCacheHit(boolean cacheHit) { this.cacheHit = cacheHit; }
        public boolean isSlowQuery() { return slowQuery; }
        public void setSlowQuery(boolean slowQuery) { this.slowQuery = slowQuery; }
        public int getAuthorizedPoolSize() { return authorizedPoolSize; }
        public void setAuthorizedPoolSize(int authorizedPoolSize) { this.authorizedPoolSize = authorizedPoolSize; }
        public double getMaxConfidence() { return maxConfidence; }
        public void setMaxConfidence(double maxConfidence) { this.maxConfidence = maxConfidence; }
        public List<CitationDto> getCitations() { return citations; }
        public void setCitations(List<CitationDto> citations) { this.citations = citations; }
        public List<Map<String, Object>> getPipelineSteps() { return pipelineSteps; }
        public void setPipelineSteps(List<Map<String, Object>> pipelineSteps) { this.pipelineSteps = pipelineSteps; }
    }
}
