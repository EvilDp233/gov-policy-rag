package com.govrag.controller;

import com.govrag.client.AiServiceClient;
import com.govrag.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/health")
@Tag(name = "系统健康检查")
public class HealthController {

    private final AiServiceClient aiServiceClient;

    public HealthController(AiServiceClient aiServiceClient) {
        this.aiServiceClient = aiServiceClient;
    }

    @GetMapping
    @Operation(summary = "检查 Java 业务网关与 Python AI 服务连通状态")
    public ApiResponse<Map<String, Object>> health() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("backend", "UP");
        map.put("aiService", aiServiceClient.health());
        return ApiResponse.ok(map);
    }
}
