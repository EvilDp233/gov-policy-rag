package com.govrag.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class QaAskRequest {
    private Long sessionId;

    @NotBlank(message = "提问内容不能为空")
    @Size(max = 2000, message = "提问长度不能超过 2000 字符")
    private String question;

    private String strategy = "hybrid_rerank";

    private String qaMode = "strict";

    private String thinkingLevel;

    @Min(1)
    @Max(10)
    private Integer topK = 5;

    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }
    public String getStrategy() { return strategy; }
    public void setStrategy(String strategy) { this.strategy = strategy; }
    public String getQaMode() { return qaMode; }
    public void setQaMode(String qaMode) { this.qaMode = qaMode; }
    public String getThinkingLevel() { return thinkingLevel; }
    public void setThinkingLevel(String thinkingLevel) { this.thinkingLevel = thinkingLevel; }
    public Integer getTopK() { return topK; }
    public void setTopK(Integer topK) { this.topK = topK; }
}
