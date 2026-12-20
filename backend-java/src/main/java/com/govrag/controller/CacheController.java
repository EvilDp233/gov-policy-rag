package com.govrag.controller;

import com.govrag.cache.PermissionScopedQaCache;
import com.govrag.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/cache")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "权限隔离缓存与可观测性")
public class CacheController {

    private final PermissionScopedQaCache qaCache;

    public CacheController(PermissionScopedQaCache qaCache) {
        this.qaCache = qaCache;
    }

    @GetMapping("/stats")
    @Operation(summary = "获取 RBAC 权限隔离缓存命中率与省流统计")
    public ApiResponse<Map<String, Object>> stats() {
        return ApiResponse.ok(qaCache.getStats());
    }

    @PostMapping("/clear")
    @Operation(summary = "手动清空缓存并递增语料版本号")
    public ApiResponse<Map<String, Object>> clear() {
        long nextVer = qaCache.invalidateAll();
        return ApiResponse.ok(Map.of("corpusVersion", nextVer, "message", "权限隔离缓存已清空并递增版本号"));
    }
}
