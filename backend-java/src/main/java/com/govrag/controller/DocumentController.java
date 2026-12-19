package com.govrag.controller;

import com.govrag.common.ApiResponse;
import com.govrag.dto.DocumentCreateRequest;
import com.govrag.dto.StatusUpdateRequest;
import com.govrag.security.UserPrincipal;
import com.govrag.service.DocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/documents")
@Tag(name = "制度知识库管理")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping
    @Operation(summary = "按当前用户密级与部门权限查询可见制度列表")
    public ApiResponse<List<Map<String, Object>>> list(
            @AuthenticationPrincipal UserPrincipal user,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) Integer securityLevel,
            @RequestParam(required = false) String status
    ) {
        return ApiResponse.ok(documentService.listVisibleDocuments(user, keyword, department, securityLevel, status));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "通过 JSON 文本录入新制度并构建索引")
    public ApiResponse<Map<String, Object>> createFromJson(
            @AuthenticationPrincipal UserPrincipal user,
            @Valid @RequestBody DocumentCreateRequest req
    ) {
        return ApiResponse.ok(documentService.createDocument(user, req, null));
    }

    @PostMapping(path = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "上传制度文件(.md/.txt/.pdf/.docx)并构建条款切片索引")
    public ApiResponse<Map<String, Object>> uploadFile(
            @AuthenticationPrincipal UserPrincipal user,
            @RequestParam String docCode,
            @RequestParam String title,
            @RequestParam String department,
            @RequestParam Integer securityLevel,
            @RequestParam(defaultValue = "v1.0") String version,
            @RequestParam(required = false) String effectiveDate,
            @RequestParam(required = false) String contentText,
            @RequestPart(required = false) MultipartFile file
    ) {
        DocumentCreateRequest req = new DocumentCreateRequest();
        req.setDocCode(docCode);
        req.setTitle(title);
        req.setDepartment(department);
        req.setSecurityLevel(securityLevel);
        req.setVersion(version);
        req.setEffectiveDate(effectiveDate);
        req.setContentText(contentText);
        return ApiResponse.ok(documentService.createDocument(user, req, file));
    }

    @GetMapping("/{id}")
    @Operation(summary = "经 RBAC 校验后获取制度完整原文")
    public ApiResponse<Map<String, Object>> detail(
            @AuthenticationPrincipal UserPrincipal user,
            @PathVariable Long id
    ) {
        return ApiResponse.ok(documentService.getDocumentDetail(user, id));
    }

    @GetMapping("/{id}/chunks")
    @Operation(summary = "查看指定制度的条款切片列表")
    public ApiResponse<List<Map<String, Object>>> chunks(
            @AuthenticationPrincipal UserPrincipal user,
            @PathVariable Long id
    ) {
        return ApiResponse.ok(documentService.getDocumentChunks(user, id));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "切换制度启用/停用状态并即时同步至检索引擎")
    public ApiResponse<Map<String, Object>> updateStatus(
            @AuthenticationPrincipal UserPrincipal user,
            @PathVariable Long id,
            @Valid @RequestBody StatusUpdateRequest req
    ) {
        return ApiResponse.ok(documentService.updateStatus(user, id, req.getStatus()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "删除制度文档并清理索引")
    public ApiResponse<Map<String, Object>> delete(
            @AuthenticationPrincipal UserPrincipal user,
            @PathVariable Long id
    ) {
        documentService.deleteDocument(user, id);
        return ApiResponse.ok(Map.of("deletedId", id));
    }

    @PostMapping("/sync-all")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "全量同步数据库制度文档至 AI 切片索引库")
    public ApiResponse<Map<String, Object>> syncAll() {
        return ApiResponse.ok(documentService.syncAllToAiIndex());
    }
}
