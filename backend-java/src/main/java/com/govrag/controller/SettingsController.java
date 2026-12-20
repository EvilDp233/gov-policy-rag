package com.govrag.controller;

import com.govrag.cache.PermissionScopedQaCache;
import com.govrag.client.AiServiceClient;
import com.govrag.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/settings/ai")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "模型与检索策略配置中心")
public class SettingsController {

    private final AiServiceClient aiServiceClient;
    private final PermissionScopedQaCache qaCache;

    public SettingsController(AiServiceClient aiServiceClient, PermissionScopedQaCache qaCache) {
        this.aiServiceClient = aiServiceClient;
        this.qaCache = qaCache;
    }

    @GetMapping
    @Operation(summary = "获取当前 AI 模型适配器与合规阈值运行配置")
    public ApiResponse<Map<String, Object>> getConfig() {
        return ApiResponse.ok(aiServiceClient.getRuntimeConfig());
    }

    @PutMapping
    @Operation(summary = "热更新模型通道（云端兼容API / Ollama私有化 / 离线溯源）与拒答阈值")
    public ApiResponse<Map<String, Object>> updateConfig(@RequestBody Map<String, Object> body) {
        Map<String, Object> payload = new HashMap<>();
        if (body.get("llmProvider") != null) payload.put("llm_provider", body.get("llmProvider"));
        if (body.get("llmBaseUrl") != null) payload.put("llm_base_url", body.get("llmBaseUrl"));
        if (body.get("llmApiKey") != null) payload.put("llm_api_key", body.get("llmApiKey"));
        if (body.get("llmModel") != null) payload.put("llm_model", body.get("llmModel"));
        if (body.get("ollamaBaseUrl") != null) payload.put("ollama_base_url", body.get("ollamaBaseUrl"));
        if (body.get("ollamaModel") != null) payload.put("ollama_model", body.get("ollamaModel"));
        if (body.get("refusalThreshold") != null) payload.put("refusal_threshold", body.get("refusalThreshold"));
        if (body.get("defaultThinkingLevel") != null) payload.put("default_thinking_level", body.get("defaultThinkingLevel"));
        Map<String, Object> updated = aiServiceClient.updateRuntimeConfig(payload);
        qaCache.invalidateAll();
        return ApiResponse.ok(updated);
    }

    @PostMapping("/test")
    @Operation(summary = "测试当前所选模型通道的实时连通性")
    public ApiResponse<Map<String, Object>> testConnectivity() {
        return ApiResponse.ok(aiServiceClient.testLlmConnectivity());
    }
}
