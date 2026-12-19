package com.govrag.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.govrag.entity.PolicyDocument;
import com.govrag.entity.SysUser;
import com.govrag.mapper.PolicyDocumentMapper;
import com.govrag.mapper.SysUserMapper;
import com.govrag.service.DocumentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 启动初始化器：幂等初始化 3 个演示角色账号与 4 份仿真央国企规章制度，并尝试同步至 AI 微服务。
 */
@Component
public class SeedDataInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SeedDataInitializer.class);

    private final SysUserMapper userMapper;
    private final PolicyDocumentMapper documentMapper;
    private final DocumentService documentService;
    private final PasswordEncoder passwordEncoder;
    private final boolean seedEnabled;
    private final String policiesDir;

    public SeedDataInitializer(
            SysUserMapper userMapper,
            PolicyDocumentMapper documentMapper,
            DocumentService documentService,
            PasswordEncoder passwordEncoder,
            @Value("${govrag.seed.enabled:true}") boolean seedEnabled,
            @Value("${govrag.seed.policies-dir:../data/sample_policies}") String policiesDir
    ) {
        this.userMapper = userMapper;
        this.documentMapper = documentMapper;
        this.documentService = documentService;
        this.passwordEncoder = passwordEncoder;
        this.seedEnabled = seedEnabled;
        this.policiesDir = policiesDir;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!seedEnabled) {
            return;
        }
        Long adminId = seedUsers();
        seedDocuments(adminId);
        // 尝试将已有制度同步至 Python AI 索引库（若 Python 尚未启动也不阻塞 Java 启动）
        try {
            var res = documentService.syncAllToAiIndex();
            log.info("Startup AI index sync finished: {}", res);
        } catch (Exception ex) {
            log.warn("Startup AI index sync deferred (Python AI service not ready yet): {}", ex.getMessage());
        }
    }

    private Long seedUsers() {
        String defaultPassHash = passwordEncoder.encode("GovRag@2026");
        List<SeedUserSpec> specs = List.of(
                new SeedUserSpec("emp_zhang", "张明（普通员工）", "EMPLOYEE", "RD", 1),
                new SeedUserSpec("mgr_li", "李华（采购经理）", "MANAGER", "PROCUREMENT", 2),
                new SeedUserSpec("fin_admin", "王强（财务风控管理员）", "ADMIN", "FINANCE", 3)
        );
        Long adminId = 1L;
        for (SeedUserSpec s : specs) {
            SysUser existing = userMapper.selectOne(
                    new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, s.username())
            );
            if (existing == null) {
                SysUser u = new SysUser();
                u.setUsername(s.username());
                u.setPasswordHash(defaultPassHash);
                u.setDisplayName(s.displayName());
                u.setRole(s.role());
                u.setDepartment(s.department());
                u.setClearanceLevel(s.clearanceLevel());
                u.setEnabled(true);
                u.setCreatedAt(LocalDateTime.now());
                userMapper.insert(u);
                existing = u;
            }
            if ("ADMIN".equals(existing.getRole())) {
                adminId = existing.getId();
            }
        }
        return adminId;
    }

    private void seedDocuments(Long adminId) {
        Path base = resolvePoliciesDir();
        if (base == null || !Files.isDirectory(base)) {
            log.warn("Sample policies directory not found: {}", policiesDir);
            return;
        }
        List<SeedDocSpec> docs = List.of(
                new SeedDocSpec("GOV-ADM-2026-01", "员工差旅费与日常报销管理办法（2026修订版）", "ALL", 1, "2026-01-01", "01_travel_expense_public.md"),
                new SeedDocSpec("GOV-SEC-2026-02", "信息系统安全与数据防泄漏管理规定", "ALL", 2, "2026-02-01", "02_infosec_dlp_internal.md"),
                new SeedDocSpec("GOV-PRO-2026-03", "采购与招投标合规审查实施细则", "PROCUREMENT", 2, "2026-03-01", "03_procurement_compliance_internal.md"),
                new SeedDocSpec("GOV-FIN-2026-04", "核心资金审批与内控风控管理细则", "FINANCE", 3, "2026-03-15", "04_fund_risk_control_confidential.md")
        );
        for (SeedDocSpec spec : docs) {
            Long cnt = documentMapper.selectCount(
                    new LambdaQueryWrapper<PolicyDocument>().eq(PolicyDocument::getDocCode, spec.docCode())
            );
            if (cnt != null && cnt > 0) {
                continue;
            }
            Path file = base.resolve(spec.fileName());
            if (!Files.exists(file)) {
                continue;
            }
            try {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                LocalDateTime now = LocalDateTime.now();
                PolicyDocument d = new PolicyDocument();
                d.setDocCode(spec.docCode());
                d.setTitle(spec.title());
                d.setDepartment(spec.department());
                d.setSecurityLevel(spec.securityLevel());
                d.setVersion("v1.0");
                d.setEffectiveDate(spec.effectiveDate());
                d.setStatus("ACTIVE");
                d.setFileName(spec.fileName());
                d.setFileFormat("md");
                d.setContentText(content);
                d.setChunkCount(0);
                d.setIndexStatus("PENDING");
                d.setUploaderId(adminId);
                d.setCreatedAt(now);
                d.setUpdatedAt(now);
                documentMapper.insert(d);
            } catch (Exception ex) {
                log.error("Failed seeding document {}", spec.fileName(), ex);
            }
        }
    }

    private Path resolvePoliciesDir() {
        List<Path> candidates = List.of(
                Path.of(policiesDir),
                Path.of("data/sample_policies"),
                Path.of("../data/sample_policies")
        );
        for (Path p : candidates) {
            if (Files.isDirectory(p)) {
                return p.toAbsolutePath().normalize();
            }
        }
        return null;
    }

    private record SeedUserSpec(String username, String displayName, String role, String department, int clearanceLevel) {}
    private record SeedDocSpec(String docCode, String title, String department, int securityLevel, String effectiveDate, String fileName) {}
}
