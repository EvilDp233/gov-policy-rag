package com.govrag.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.govrag.cache.PermissionScopedQaCache;
import com.govrag.client.AiServiceClient;
import com.govrag.common.BizException;
import com.govrag.common.ErrorCode;
import com.govrag.dto.DocumentCreateRequest;
import com.govrag.entity.PolicyDocument;
import com.govrag.mapper.PolicyDocumentMapper;
import com.govrag.security.SecurityLevel;
import com.govrag.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DocumentService {
    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final PolicyDocumentMapper documentMapper;
    private final AiServiceClient aiServiceClient;
    private final PermissionScopedQaCache qaCache;

    public DocumentService(PolicyDocumentMapper documentMapper, AiServiceClient aiServiceClient, PermissionScopedQaCache qaCache) {
        this.documentMapper = documentMapper;
        this.aiServiceClient = aiServiceClient;
        this.qaCache = qaCache;
    }

    public List<Map<String, Object>> listVisibleDocuments(
            UserPrincipal user,
            String keyword,
            String department,
            Integer securityLevel,
            String status
    ) {
        LambdaQueryWrapper<PolicyDocument> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(PolicyDocument::getTitle, kw).or().like(PolicyDocument::getDocCode, kw));
        }
        if (department != null && !department.isBlank()) {
            wrapper.eq(PolicyDocument::getDepartment, department.trim().toUpperCase());
        }
        if (securityLevel != null) {
            wrapper.eq(PolicyDocument::getSecurityLevel, securityLevel);
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq(PolicyDocument::getStatus, status.trim().toUpperCase());
        }
        wrapper.orderByDesc(PolicyDocument::getId);

        List<PolicyDocument> docs = documentMapper.selectList(wrapper);
        return docs.stream()
                .filter(d -> user.canAccessDocument(d.getDepartment(), d.getSecurityLevel()))
                .map(this::toSummaryMap)
                .toList();
    }

    public Map<String, Object> createDocument(UserPrincipal user, DocumentCreateRequest req, MultipartFile file) {
        if (!"ADMIN".equalsIgnoreCase(user.getRole()) && !"MANAGER".equalsIgnoreCase(user.getRole())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅部门经理或管理员可上传制度文档");
        }
        String dept = req.getDepartment().trim().toUpperCase();
        int secLevel = req.getSecurityLevel();
        if (!user.isAdmin()) {
            if (secLevel > user.getClearanceLevel()) {
                throw new BizException(ErrorCode.FORBIDDEN, "不能上传高于自身密级权限的制度文档");
            }
            if (!"ALL".equals(dept) && !user.getDepartment().equalsIgnoreCase(dept)) {
                throw new BizException(ErrorCode.FORBIDDEN, "非管理员仅可上传本部门或全员通用制度");
            }
        }

        Long existing = documentMapper.selectCount(
                new LambdaQueryWrapper<PolicyDocument>().eq(PolicyDocument::getDocCode, req.getDocCode().trim())
        );
        if (existing != null && existing > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "制度编号已存在：" + req.getDocCode());
        }

        String fileName = req.getDocCode().trim() + ".md";
        String fileFormat = "md";
        String contentText = req.getContentText();
        String fileBase64 = null;

        if (file != null && !file.isEmpty()) {
            fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : fileName;
            int dot = fileName.lastIndexOf('.');
            fileFormat = (dot >= 0 && dot < fileName.length() - 1) ? fileName.substring(dot + 1).toLowerCase() : "txt";
            try {
                byte[] bytes = file.getBytes();
                if ("md".equals(fileFormat) || "txt".equals(fileFormat)) {
                    contentText = new String(bytes, StandardCharsets.UTF_8);
                } else {
                    fileBase64 = Base64.getEncoder().encodeToString(bytes);
                    contentText = "";
                }
            } catch (Exception ex) {
                throw new BizException(ErrorCode.BAD_REQUEST, "读取上传文件失败：" + ex.getMessage());
            }
        }

        if ((contentText == null || contentText.isBlank()) && fileBase64 == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请上传制度文件或填写制度正文内容");
        }

        LocalDateTime now = LocalDateTime.now();
        PolicyDocument doc = new PolicyDocument();
        doc.setDocCode(req.getDocCode().trim());
        doc.setTitle(req.getTitle().trim());
        doc.setDepartment(dept);
        doc.setSecurityLevel(secLevel);
        doc.setVersion(req.getVersion() != null && !req.getVersion().isBlank() ? req.getVersion().trim() : "v1.0");
        doc.setEffectiveDate(req.getEffectiveDate());
        doc.setStatus("ACTIVE");
        doc.setFileName(fileName);
        doc.setFileFormat(fileFormat);
        doc.setContentText(contentText != null ? contentText : "");
        doc.setChunkCount(0);
        doc.setIndexStatus("PENDING");
        doc.setUploaderId(user.getUserId());
        doc.setCreatedAt(now);
        doc.setUpdatedAt(now);
        documentMapper.insert(doc);

        try {
            AiServiceClient.UpsertIndexResult idxRes = aiServiceClient.upsertDocument(
                    doc.getId(), doc.getDocCode(), doc.getTitle(), doc.getDepartment(),
                    doc.getSecurityLevel(), doc.getStatus(),
                    (contentText != null && !contentText.isBlank()) ? contentText : null,
                    fileBase64, fileFormat
            );
            doc.setChunkCount(idxRes.chunkCount());
            if ((doc.getContentText() == null || doc.getContentText().isBlank()) && idxRes.extractedText() != null) {
                doc.setContentText(idxRes.extractedText());
            }
            doc.setIndexStatus("INDEXED");
            doc.setUpdatedAt(LocalDateTime.now());
            documentMapper.updateById(doc);
            qaCache.invalidateAll();
        } catch (BizException ex) {
            doc.setIndexStatus("FAILED");
            documentMapper.updateById(doc);
            throw ex;
        }
        return toSummaryMap(doc);
    }

    public List<Map<String, Object>> getDocumentChunks(UserPrincipal user, Long docId) {
        PolicyDocument doc = requireDoc(docId);
        if (!user.canAccessDocument(doc.getDepartment(), doc.getSecurityLevel())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查阅该制度的切片内容");
        }
        return aiServiceClient.getDocumentChunks(docId);
    }

    public Map<String, Object> getDocumentDetail(UserPrincipal user, Long docId) {
        PolicyDocument doc = requireDoc(docId);
        if (!user.canAccessDocument(doc.getDepartment(), doc.getSecurityLevel())) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前密级或部门权限不足，禁止查阅该制度全文");
        }
        Map<String, Object> m = toSummaryMap(doc);
        m.put("contentText", doc.getContentText());
        return m;
    }

    public Map<String, Object> updateStatus(UserPrincipal user, Long docId, String status) {
        PolicyDocument doc = requireDoc(docId);
        if (!user.isAdmin()) {
            if (!"MANAGER".equalsIgnoreCase(user.getRole()) || !user.canAccessDocument(doc.getDepartment(), doc.getSecurityLevel())) {
                throw new BizException(ErrorCode.FORBIDDEN, "无权变更该制度状态");
            }
        }
        String normalized = status.trim().toUpperCase();
        doc.setStatus(normalized);
        doc.setUpdatedAt(LocalDateTime.now());
        documentMapper.updateById(doc);
        aiServiceClient.updateDocumentStatus(docId, normalized);
        qaCache.invalidateAll();
        return toSummaryMap(doc);
    }

    public void deleteDocument(UserPrincipal user, Long docId) {
        if (!user.isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅系统管理员可删除制度文档");
        }
        requireDoc(docId);
        documentMapper.deleteById(docId);
        aiServiceClient.deleteDocument(docId);
        qaCache.invalidateAll();
    }

    public Map<String, Object> syncAllToAiIndex() {
        List<PolicyDocument> docs = documentMapper.selectList(null);
        int synced = 0;
        int failed = 0;
        for (PolicyDocument doc : docs) {
            try {
                AiServiceClient.UpsertIndexResult res = aiServiceClient.upsertDocument(
                        doc.getId(), doc.getDocCode(), doc.getTitle(), doc.getDepartment(),
                        doc.getSecurityLevel(), doc.getStatus(), doc.getContentText(), null, doc.getFileFormat()
                );
                if (res == null) {
                    failed++;
                    continue;
                }
                doc.setChunkCount(res.chunkCount());
                doc.setIndexStatus("INDEXED");
                doc.setUpdatedAt(LocalDateTime.now());
                documentMapper.updateById(doc);
                synced++;
            } catch (Exception ex) {
                log.warn("Failed syncing doc {} ({}): {}", doc.getId(), doc.getDocCode(), ex.getMessage());
                doc.setIndexStatus("PENDING");
                documentMapper.updateById(doc);
                failed++;
            }
        }
        if (synced > 0) {
            qaCache.invalidateAll();
        }
        return Map.of("total", docs.size(), "synced", synced, "failed", failed);
    }

    private PolicyDocument requireDoc(Long docId) {
        PolicyDocument doc = documentMapper.selectById(docId);
        if (doc == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "制度文档不存在: " + docId);
        }
        return doc;
    }

    private Map<String, Object> toSummaryMap(PolicyDocument d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId());
        m.put("docCode", d.getDocCode());
        m.put("title", d.getTitle());
        m.put("department", d.getDepartment());
        m.put("departmentLabel", SecurityLevel.deptLabel(d.getDepartment()));
        m.put("securityLevel", d.getSecurityLevel());
        m.put("securityCode", SecurityLevel.code(d.getSecurityLevel()));
        m.put("securityLabel", SecurityLevel.label(d.getSecurityLevel()));
        m.put("version", d.getVersion());
        m.put("effectiveDate", d.getEffectiveDate());
        m.put("status", d.getStatus());
        m.put("fileName", d.getFileName());
        m.put("fileFormat", d.getFileFormat());
        m.put("chunkCount", d.getChunkCount());
        m.put("indexStatus", d.getIndexStatus());
        m.put("createdAt", d.getCreatedAt());
        m.put("updatedAt", d.getUpdatedAt());
        return m;
    }
}
