package com.govrag.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.govrag.common.BizException;
import com.govrag.common.ErrorCode;
import com.govrag.common.TraceIdHolder;
import com.govrag.dto.CitationDto;
import com.govrag.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

@Component
public class AiServiceClient {
    private static final Logger log = LoggerFactory.getLogger(AiServiceClient.class);

    private final RestClient restClient;
    private final HttpClient streamingHttpClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String internalToken;

    public AiServiceClient(
            @Value("${govrag.ai-service.base-url}") String baseUrl,
            @Value("${govrag.ai-service.internal-token}") String internalToken,
            @Value("${govrag.ai-service.timeout-seconds:40}") int timeoutSeconds,
            ObjectMapper objectMapper
    ) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(timeoutSeconds * 1_000);
        this.restClient = RestClient.builder()
                .baseUrl(this.baseUrl)
                .requestFactory(factory)
                .build();
        this.streamingHttpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(8))
                .build();
        this.internalToken = internalToken;
    }

    public Map<String, Object> health() {
        try {
            JsonNode node = restClient.get()
                    .uri("/internal/v1/health")
                    .retrieve()
                    .body(JsonNode.class);
            Map<String, Object> res = new HashMap<>();
            if (node != null) {
                res.put("status", node.path("status").asText("UP"));
                res.put("chunkCount", node.path("chunk_count").asInt(0));
                res.put("llmProvider", node.path("llm_provider").asText("unknown"));
                res.put("llmModel", node.path("llm_model").asText(""));
                res.put("hasApiKey", node.path("has_api_key").asBoolean(false));
                res.put("storageBackend", node.path("storage_backend").asText("sqlite"));
                res.put("refusalThreshold", node.path("refusal_threshold").asDouble(0.45));
                res.put("defaultThinkingLevel", node.path("default_thinking_level").asText("medium"));
            }
            return res;
        } catch (Exception ex) {
            return Map.of("status", "DOWN", "error", ex.getMessage());
        }
    }

    public Map<String, Object> getRuntimeConfig() {
        try {
            JsonNode node = restClient.get()
                    .uri("/internal/v1/config")
                    .header("X-Internal-Token", internalToken)
                    .retrieve()
                    .body(JsonNode.class);
            return toConfigMap(node);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "读取 AI 运行配置失败：" + ex.getMessage());
        }
    }

    public Map<String, Object> updateRuntimeConfig(Map<String, Object> payload) {
        try {
            JsonNode node = restClient.put()
                    .uri("/internal/v1/config")
                    .header("X-Internal-Token", internalToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            return toConfigMap(node);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "更新 AI 运行配置失败：" + ex.getMessage());
        }
    }

    public Map<String, Object> testLlmConnectivity() {
        try {
            JsonNode node = restClient.post()
                    .uri("/internal/v1/config/test-llm")
                    .header("X-Internal-Token", internalToken)
                    .retrieve()
                    .body(JsonNode.class);
            Map<String, Object> m = new LinkedHashMap<>();
            if (node != null) {
                m.put("ok", node.path("ok").asBoolean(false));
                m.put("provider", node.path("provider").asText(""));
                m.put("message", node.path("message").asText(""));
            }
            return m;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "测试模型连通性失败：" + ex.getMessage());
        }
    }

    private Map<String, Object> toConfigMap(JsonNode node) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (node != null) {
            m.put("llmProvider", node.path("llm_provider").asText("local_extractive"));
            m.put("llmBaseUrl", node.path("llm_base_url").asText(""));
            m.put("llmApiKeyMasked", node.path("llm_api_key_masked").asText(""));
            m.put("hasApiKey", node.path("has_api_key").asBoolean(false));
            m.put("llmModel", node.path("llm_model").asText(""));
            m.put("ollamaBaseUrl", node.path("ollama_base_url").asText(""));
            m.put("ollamaModel", node.path("ollama_model").asText(""));
            m.put("refusalThreshold", node.path("refusal_threshold").asDouble(0.45));
            m.put("defaultThinkingLevel", node.path("default_thinking_level").asText("medium"));
            m.put("storageBackend", node.path("storage_backend").asText("sqlite"));
        }
        return m;
    }

    public UpsertIndexResult upsertDocument(
            Long docId,
            String docCode,
            String docTitle,
            String department,
            int securityLevel,
            String status,
            String contentText,
            String fileBase64,
            String fileFormat
    ) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("doc_id", docId);
        payload.put("doc_code", docCode);
        payload.put("doc_title", docTitle);
        payload.put("department", department);
        payload.put("security_level", securityLevel);
        payload.put("status", status);
        payload.put("content_text", contentText);
        payload.put("file_base64", fileBase64);
        payload.put("file_format", fileFormat);

        try {
            JsonNode node = restClient.post()
                    .uri("/internal/v1/index/upsert")
                    .header("X-Internal-Token", internalToken)
                    .header(TraceIdHolder.HEADER_NAME, TraceIdHolder.getOrGenerate())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            if (node == null) {
                throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "AI 索引服务返回为空");
            }
            return new UpsertIndexResult(
                    node.path("chunk_count").asInt(0),
                    node.path("extracted_text").asText(contentText != null ? contentText : "")
            );
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to upsert document {} into AI service", docId, ex);
            throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "同步制度切片到 AI 服务失败：" + ex.getMessage());
        }
    }

    public void updateDocumentStatus(Long docId, String status) {
        try {
            restClient.post()
                    .uri("/internal/v1/index/status")
                    .header("X-Internal-Token", internalToken)
                    .header(TraceIdHolder.HEADER_NAME, TraceIdHolder.getOrGenerate())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("doc_id", docId, "status", status))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Failed to sync document {} status {} to AI service: {}", docId, status, ex.getMessage());
            throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "同步文档停启状态至 AI 索引失败");
        }
    }

    public void deleteDocument(Long docId) {
        try {
            restClient.delete()
                    .uri("/internal/v1/index/{docId}", docId)
                    .header("X-Internal-Token", internalToken)
                    .header(TraceIdHolder.HEADER_NAME, TraceIdHolder.getOrGenerate())
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Failed to delete document {} from AI index: {}", docId, ex.getMessage());
        }
    }

    public List<Map<String, Object>> getDocumentChunks(Long docId) {
        try {
            JsonNode arr = restClient.get()
                    .uri("/internal/v1/index/{docId}/chunks", docId)
                    .header("X-Internal-Token", internalToken)
                    .header(TraceIdHolder.HEADER_NAME, TraceIdHolder.getOrGenerate())
                    .retrieve()
                    .body(JsonNode.class);
            List<Map<String, Object>> chunks = new ArrayList<>();
            if (arr != null && arr.isArray()) {
                for (JsonNode n : arr) {
                    Map<String, Object> item = new HashMap<>();
                    item.put("chunkId", n.path("chunk_id").asText());
                    item.put("chapter", n.path("chapter").asText());
                    item.put("articleNo", n.path("article_no").asText());
                    item.put("chunkIndex", n.path("chunk_index").asInt());
                    item.put("content", n.path("content").asText());
                    item.put("status", n.path("status").asText());
                    chunks.add(item);
                }
            }
            return chunks;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "读取切片预览失败：" + ex.getMessage());
        }
    }

    public AiRagResult queryRag(
            String maskedQuestion,
            UserPrincipal user,
            String strategy,
            String qaMode,
            String thinkingLevel,
            int topK,
            String traceId,
            List<Map<String, String>> history
    ) {
        Map<String, Object> authCtx = Map.of(
                "user_id", user.getUserId(),
                "role", user.getRole(),
                "department", user.getDepartment(),
                "clearance_level", user.getClearanceLevel()
        );
        Map<String, Object> payload = new HashMap<>();
        payload.put("question", maskedQuestion);
        payload.put("auth_context", authCtx);
        payload.put("strategy", strategy);
        payload.put("qa_mode", qaMode != null ? qaMode : "strict");
        if (thinkingLevel != null && !thinkingLevel.isBlank()) {
            payload.put("thinking_level", thinkingLevel);
        }
        payload.put("top_k", topK);
        payload.put("trace_id", traceId);
        payload.put("history", history != null ? history : List.of());

        try {
            JsonNode node = restClient.post()
                    .uri("/internal/v1/rag/query")
                    .header("X-Internal-Token", internalToken)
                    .header(TraceIdHolder.HEADER_NAME, traceId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            if (node == null) {
                throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "AI 问答服务返回为空");
            }
            List<CitationDto> citations = new ArrayList<>();
            JsonNode citArr = node.path("citations");
            if (citArr.isArray()) {
                for (JsonNode c : citArr) {
                    CitationDto dto = new CitationDto();
                    dto.setChunkId(c.path("chunk_id").asText());
                    dto.setDocId(c.path("doc_id").asLong());
                    dto.setDocCode(c.path("doc_code").asText());
                    dto.setDocTitle(c.path("doc_title").asText());
                    dto.setDepartment(c.path("department").asText());
                    dto.setSecurityLevel(c.path("security_level").asInt());
                    dto.setChapter(c.path("chapter").asText());
                    dto.setArticleNo(c.path("article_no").asText());
                    dto.setSnippet(c.path("snippet").asText());
                    dto.setScore(c.path("score").asDouble());
                    citations.add(dto);
                }
            }
            List<Map<String, Object>> steps = new ArrayList<>();
            JsonNode stepArr = node.path("pipeline_steps");
            if (stepArr.isArray()) {
                for (JsonNode s : stepArr) {
                    Map<String, Object> st = new LinkedHashMap<>();
                    st.put("step", s.path("step").asText());
                    st.put("status", s.path("status").asText("ok"));
                    st.put("detail", s.path("detail").asText());
                    st.put("durationMs", s.path("duration_ms").asInt(0));
                    steps.add(st);
                }
            }
            Map<String, Object> usageMap = null;
            JsonNode uNode = node.path("usage");
            if (uNode != null && !uNode.isMissingNode() && !uNode.isNull()) {
                usageMap = new LinkedHashMap<>();
                usageMap.put("promptTokens", uNode.path("prompt_tokens").asInt(0));
                usageMap.put("completionTokens", uNode.path("completion_tokens").asInt(0));
                usageMap.put("reasoningTokens", uNode.path("reasoning_tokens").asInt(0));
                usageMap.put("totalTokens", uNode.path("total_tokens").asInt(0));
                usageMap.put("estimatedCostCny", uNode.path("estimated_cost_cny").asDouble(0.0));
            }
            return new AiRagResult(
                    node.path("intent").asText("policy_qa"),
                    node.path("rewritten_query").isNull() ? null : node.path("rewritten_query").asText(null),
                    node.path("answer").asText(""),
                    node.path("reasoning_content").isNull() ? null : node.path("reasoning_content").asText(null),
                    node.path("thinking_level").asText("medium"),
                    usageMap,
                    node.path("refused").asBoolean(false),
                    node.path("refusal_reason").isNull() ? null : node.path("refusal_reason").asText(null),
                    node.path("retrieval_strategy").asText(strategy),
                    node.path("llm_provider").asText("local_extractive"),
                    node.path("authorized_pool_size").asInt(0),
                    node.path("max_confidence").asDouble(0.0),
                    citations,
                    steps
            );
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("AI RAG query failed [traceId={}]", traceId, ex);
            throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "调用 AI 检索引擎失败：" + ex.getMessage());
        }
    }

    public void streamRag(
            String maskedQuestion,
            UserPrincipal user,
            String strategy,
            String qaMode,
            String thinkingLevel,
            int topK,
            String traceId,
            List<Map<String, String>> history,
            Consumer<JsonNode> eventConsumer
    ) {
        Map<String, Object> authCtx = Map.of(
                "user_id", user.getUserId(),
                "role", user.getRole(),
                "department", user.getDepartment(),
                "clearance_level", user.getClearanceLevel()
        );
        Map<String, Object> payload = new HashMap<>();
        payload.put("question", maskedQuestion);
        payload.put("auth_context", authCtx);
        payload.put("strategy", strategy);
        payload.put("qa_mode", qaMode != null ? qaMode : "strict");
        if (thinkingLevel != null && !thinkingLevel.isBlank()) {
            payload.put("thinking_level", thinkingLevel);
        }
        payload.put("top_k", topK);
        payload.put("trace_id", traceId);
        payload.put("history", history != null ? history : List.of());

        try {
            String jsonBody = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/internal/v1/rag/query/stream"))
                    .timeout(Duration.ofSeconds(110))
                    .header("Content-Type", "application/json")
                    .header("Accept", "text/event-stream")
                    .header("X-Internal-Token", internalToken)
                    .header(TraceIdHolder.HEADER_NAME, traceId)
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<Stream<String>> response = streamingHttpClient.send(request, HttpResponse.BodyHandlers.ofLines());
            if (response.statusCode() != 200) {
                throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "AI 流式引擎返回 HTTP " + response.statusCode());
            }
            try (Stream<String> lines = response.body()) {
                lines.forEach(line -> {
                    if (line == null || !line.startsWith("data:")) {
                        return;
                    }
                    String data = line.substring(5).trim();
                    if (data.isEmpty() || "[DONE]".equals(data)) {
                        return;
                    }
                    try {
                        JsonNode node = objectMapper.readTree(data);
                        eventConsumer.accept(node);
                    } catch (Exception parseEx) {
                        log.warn("Failed to parse SSE chunk: {}", parseEx.getMessage());
                    }
                });
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("AI RAG stream failed [traceId={}]", traceId, ex);
            throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "流式调用 AI 引擎失败：" + ex.getMessage());
        }
    }

    public AiRagResult parseRagResultNode(JsonNode node, String defaultStrategy) {
        List<CitationDto> citations = new ArrayList<>();
        JsonNode citArr = node.path("citations");
        if (citArr.isArray()) {
            for (JsonNode c : citArr) {
                CitationDto dto = new CitationDto();
                dto.setChunkId(c.path("chunk_id").asText());
                dto.setDocId(c.path("doc_id").asLong());
                dto.setDocCode(c.path("doc_code").asText());
                dto.setDocTitle(c.path("doc_title").asText());
                dto.setDepartment(c.path("department").asText());
                dto.setSecurityLevel(c.path("security_level").asInt());
                dto.setChapter(c.path("chapter").asText());
                dto.setArticleNo(c.path("article_no").asText());
                dto.setSnippet(c.path("snippet").asText());
                dto.setScore(c.path("score").asDouble());
                citations.add(dto);
            }
        }
        List<Map<String, Object>> steps = new ArrayList<>();
        JsonNode stepArr = node.path("pipeline_steps");
        if (stepArr.isArray()) {
            for (JsonNode s : stepArr) {
                Map<String, Object> st = new LinkedHashMap<>();
                st.put("step", s.path("step").asText());
                st.put("status", s.path("status").asText("ok"));
                st.put("detail", s.path("detail").asText());
                st.put("durationMs", s.path("duration_ms").asInt(0));
                steps.add(st);
            }
        }
        Map<String, Object> usageMap = null;
        JsonNode uNode = node.path("usage");
        if (uNode != null && !uNode.isMissingNode() && !uNode.isNull()) {
            usageMap = new LinkedHashMap<>();
            usageMap.put("promptTokens", uNode.path("prompt_tokens").asInt(0));
            usageMap.put("completionTokens", uNode.path("completion_tokens").asInt(0));
            usageMap.put("reasoningTokens", uNode.path("reasoning_tokens").asInt(0));
            usageMap.put("totalTokens", uNode.path("total_tokens").asInt(0));
            usageMap.put("estimatedCostCny", uNode.path("estimated_cost_cny").asDouble(0.0));
        }
        return new AiRagResult(
                node.path("intent").asText("policy_qa"),
                node.path("rewritten_query").isNull() ? null : node.path("rewritten_query").asText(null),
                node.path("answer").asText(""),
                node.path("reasoning_content").isNull() ? null : node.path("reasoning_content").asText(null),
                node.path("thinking_level").asText("medium"),
                usageMap,
                node.path("refused").asBoolean(false),
                node.path("refusal_reason").isNull() ? null : node.path("refusal_reason").asText(null),
                node.path("retrieval_strategy").asText(defaultStrategy),
                node.path("llm_provider").asText("local_extractive"),
                node.path("authorized_pool_size").asInt(0),
                node.path("max_confidence").asDouble(0.0),
                citations,
                steps
        );
    }

    public JsonNode runEvaluation(int topK) {
        try {
            JsonNode node = restClient.post()
                    .uri("/internal/v1/eval/run")
                    .header("X-Internal-Token", internalToken)
                    .header(TraceIdHolder.HEADER_NAME, TraceIdHolder.getOrGenerate())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("top_k", topK))
                    .retrieve()
                    .body(JsonNode.class);
            if (node == null) {
                throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "离线评测返回为空");
            }
            return node;
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Offline evaluation call failed", ex);
            throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "调用离线评测引擎失败：" + ex.getMessage());
        }
    }

    public JsonNode analyzeComplianceReview(
            String title,
            String docType,
            String contentText,
            String fileBase64,
            String fileFormat,
            UserPrincipal user,
            String thinkingLevel
    ) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("title", title);
        payload.put("doc_type", docType);
        payload.put("content_text", contentText);
        payload.put("file_base64", fileBase64);
        payload.put("file_format", fileFormat);
        payload.put("thinking_level", thinkingLevel != null ? thinkingLevel : "medium");
        payload.put("auth_context", Map.of(
                "user_id", user.getUserId(),
                "role", user.getRole(),
                "department", user.getDepartment(),
                "clearance_level", user.getClearanceLevel()
        ));
        try {
            JsonNode node = restClient.post()
                    .uri("/internal/v1/review/analyze")
                    .header("X-Internal-Token", internalToken)
                    .header(TraceIdHolder.HEADER_NAME, TraceIdHolder.getOrGenerate())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            if (node == null) {
                throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "合同合规审查返回为空");
            }
            return node;
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Compliance review call failed", ex);
            throw new BizException(ErrorCode.AI_SERVICE_UNAVAILABLE, "调用合同合规审查引擎失败：" + ex.getMessage());
        }
    }

    public record UpsertIndexResult(int chunkCount, String extractedText) {}

    public record AiRagResult(
            String intent,
            String rewrittenQuery,
            String answer,
            String reasoningContent,
            String thinkingLevel,
            Map<String, Object> usage,
            boolean refused,
            String refusalReason,
            String retrievalStrategy,
            String llmProvider,
            int authorizedPoolSize,
            double maxConfidence,
            List<CitationDto> citations,
            List<Map<String, Object>> pipelineSteps
    ) {}
}
