package com.govrag.controller;

import com.govrag.common.ApiResponse;
import com.govrag.service.UserAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "RBAC 用户与权限矩阵")
public class UserAdminController {

    private final UserAdminService userAdminService;

    public UserAdminController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping
    @Operation(summary = "查询全部用户及其部门/密级权限")
    public ApiResponse<List<Map<String, Object>>> list() {
        return ApiResponse.ok(userAdminService.listUsers());
    }

    @PostMapping
    @Operation(summary = "新增系统用户并分配角色、部门与密级")
    public ApiResponse<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        return ApiResponse.ok(userAdminService.createUser(body));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "动态调整用户角色、部门、密级或启停状态")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(userAdminService.updateUser(id, body));
    }

    @GetMapping("/permission-matrix")
    @Operation(summary = "实时获取「用户 × 制度文档」访问权限矩阵")
    public ApiResponse<Map<String, Object>> matrix() {
        return ApiResponse.ok(userAdminService.buildPermissionMatrix());
    }
}
