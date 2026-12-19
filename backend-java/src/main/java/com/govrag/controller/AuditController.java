package com.govrag.controller;

import com.govrag.common.ApiResponse;
import com.govrag.service.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/audit")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "全链路审计日志")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/logs")
    @Operation(summary = "分页查询问答安全审计日志")
    public ApiResponse<Map<String, Object>> logs(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Boolean refused,
            @RequestParam(required = false) Boolean desensitized,
            @RequestParam(required = false) String keyword
    ) {
        return ApiResponse.ok(auditService.queryLogs(page, size, username, refused, desensitized, keyword));
    }

    @GetMapping("/stats")
    @Operation(summary = "获取安全审计概览指标")
    public ApiResponse<Map<String, Object>> stats() {
        return ApiResponse.ok(auditService.getStats());
    }

    @GetMapping("/logs/export")
    @Operation(summary = "导出审计日志 CSV 文件")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Boolean refused,
            @RequestParam(required = false) Boolean desensitized,
            @RequestParam(required = false) String keyword
    ) {
        byte[] csv = auditService.exportCsv(username, refused, desensitized, keyword);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=govrag-audit-logs.csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }
}
