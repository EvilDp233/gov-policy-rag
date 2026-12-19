package com.govrag.controller;

import com.govrag.common.ApiResponse;
import com.govrag.dto.LoginRequest;
import com.govrag.security.UserPrincipal;
import com.govrag.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "认证与角色权限")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/demo-accounts")
    @Operation(summary = "获取预置演示角色列表")
    public ApiResponse<List<Map<String, Object>>> demoAccounts() {
        return ApiResponse.ok(authService.listDemoAccounts());
    }

    @PostMapping("/login")
    @Operation(summary = "用户名密码登录并签发 JWT")
    public ApiResponse<Map<String, Object>> login(@Valid @RequestBody LoginRequest req) {
        return ApiResponse.ok(authService.login(req));
    }

    @GetMapping("/me")
    @Operation(summary = "获取当前登录用户权限画像")
    public ApiResponse<Map<String, Object>> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(authService.toUserProfile(principal));
    }
}
