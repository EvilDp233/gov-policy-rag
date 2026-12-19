package com.govrag.controller;

import com.govrag.common.ApiResponse;
import com.govrag.security.UserPrincipal;
import com.govrag.service.EvalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/eval")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "离线评测看板")
public class EvalController {

    private final EvalService evalService;

    public EvalController(EvalService evalService) {
        this.evalService = evalService;
    }

    @PostMapping("/run")
    @Operation(summary = "一键运行 30 条标准集多策略对比评测并落库")
    public ApiResponse<Map<String, Object>> run(
            @AuthenticationPrincipal UserPrincipal user,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        String runName = body != null && body.get("runName") != null ? String.valueOf(body.get("runName")) : null;
        int topK = body != null && body.get("topK") instanceof Number n ? n.intValue() : 5;
        return ApiResponse.ok(evalService.triggerEvaluation(user, runName, topK));
    }

    @GetMapping("/runs")
    @Operation(summary = "获取历史评测批次列表")
    public ApiResponse<List<Map<String, Object>>> list() {
        return ApiResponse.ok(evalService.listRuns());
    }

    @GetMapping("/runs/{id}")
    @Operation(summary = "获取单次评测汇总与逐条用例明细")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        return ApiResponse.ok(evalService.getRunDetail(id));
    }
}
