package com.govrag.controller;

import com.govrag.common.ApiResponse;
import com.govrag.security.UserPrincipal;
import com.govrag.service.ComplianceReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/reviews")
@Tag(name = "合同与采购智能合规审查")
public class ComplianceReviewController {

    private final ComplianceReviewService reviewService;

    public ComplianceReviewController(ComplianceReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    @Operation(summary = "查询历史合规审查台账")
    public ApiResponse<List<Map<String, Object>>> list(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(reviewService.listReviews(user));
    }

    @GetMapping("/{id}")
    @Operation(summary = "获取单份审查报告完整风险明细")
    public ApiResponse<Map<String, Object>> detail(@AuthenticationPrincipal UserPrincipal user, @PathVariable Long id) {
        return ApiResponse.ok(reviewService.getReviewDetail(user, id));
    }

    @PostMapping(path = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传文件或提交正文执行双引擎合规审查（硬规则 + 授权制度 RAG + AI 语义风控）")
    public ApiResponse<Map<String, Object>> analyzeMultipart(
            @AuthenticationPrincipal UserPrincipal user,
            @RequestParam String title,
            @RequestParam(defaultValue = "采购合同") String docType,
            @RequestParam(required = false) String contentText,
            @RequestParam(defaultValue = "medium") String thinkingLevel,
            @RequestPart(required = false) MultipartFile file
    ) {
        return ApiResponse.ok(reviewService.analyze(user, title, docType, contentText, file, thinkingLevel));
    }

    @PostMapping(path = "/analyze", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "提交 JSON 文本执行双引擎合规审查")
    public ApiResponse<Map<String, Object>> analyzeJson(
            @AuthenticationPrincipal UserPrincipal user,
            @RequestBody Map<String, String> body
    ) {
        return ApiResponse.ok(reviewService.analyze(
                user,
                body.get("title"),
                body.getOrDefault("docType", "采购合同"),
                body.get("contentText"),
                null,
                body.getOrDefault("thinkingLevel", "medium")
        ));
    }

    @GetMapping("/{id}/report")
    @Operation(summary = "导出可打印的 HTML 合规审查报告")
    public ResponseEntity<byte[]> exportReport(@AuthenticationPrincipal UserPrincipal user, @PathVariable Long id) {
        byte[] html = reviewService.exportHtmlReport(user, id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=govrag-compliance-review-" + id + ".html")
                .contentType(MediaType.parseMediaType("text/html; charset=UTF-8"))
                .body(html);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除指定审查记录")
    public ApiResponse<Map<String, Object>> remove(@AuthenticationPrincipal UserPrincipal user, @PathVariable Long id) {
        reviewService.deleteReview(user, id);
        return ApiResponse.ok(Map.of("deletedId", id));
    }
}
