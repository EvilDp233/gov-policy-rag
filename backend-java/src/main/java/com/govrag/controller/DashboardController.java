package com.govrag.controller;

import com.govrag.common.ApiResponse;
import com.govrag.security.UserPrincipal;
import com.govrag.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "合规总览驾驶舱")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/overview")
    @Operation(summary = "获取当前权限视角下的合规驾驶舱统计与分布数据")
    public ApiResponse<Map<String, Object>> overview(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(dashboardService.getOverview(user));
    }
}
