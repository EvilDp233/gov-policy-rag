package com.govrag;

import com.govrag.client.AiServiceClient;
import com.govrag.desensitize.DesensitizeResult;
import com.govrag.desensitize.PiiDesensitizer;
import com.govrag.dto.CitationDto;
import com.govrag.dto.LoginRequest;
import com.govrag.dto.QaAskRequest;
import com.govrag.entity.QaAuditLog;
import com.govrag.mapper.QaAuditLogMapper;
import com.govrag.security.UserPrincipal;
import com.govrag.service.AuthService;
import com.govrag.service.DocumentService;
import com.govrag.service.QaService;
import com.govrag.service.UserAdminService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;

@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:govrag_test_v2;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "govrag.seed.policies-dir=../data/sample_policies"
})
class GovPolicyRagBackendTests {

    @Autowired
    private PiiDesensitizer piiDesensitizer;

    @Autowired
    private AuthService authService;

    @Autowired
    private DocumentService documentService;

    @Autowired
    private QaService qaService;

    @Autowired
    private QaAuditLogMapper auditLogMapper;

    @Autowired
    private UserAdminService userAdminService;

    @MockBean
    private AiServiceClient aiServiceClient;

    @Test
    void testPiiDesensitizerMasksAllFiveTypesWithoutOverlap() {
        String raw = "工号EMP20260088，身份证44030119980512123X，银行卡6222021234567890123，手机13812345678，邮箱zhangsan@corp.cn";
        DesensitizeResult res = piiDesensitizer.desensitize(raw);

        assertThat(res.isDesensitized()).isTrue();
        assertThat(res.getTypes()).containsExactlyInAnyOrder("ID_CARD", "BANK_CARD", "PHONE", "EMAIL", "EMP_NO");
        assertThat(res.getMaskedText()).doesNotContain("44030119980512123X");
        assertThat(res.getMaskedText()).doesNotContain("6222021234567890123");
        assertThat(res.getMaskedText()).doesNotContain("13812345678");
        assertThat(res.getMaskedText()).doesNotContain("EMP20260088");
        assertThat(res.getMaskedText()).contains("138****5678");
        assertThat(res.getMaskedText()).contains("440***********123X");
    }

    @Test
    void testDocumentRbacVisibilityIsolationAndMatrix() {
        UserPrincipal emp = new UserPrincipal(1L, "emp_zhang", "张明", "EMPLOYEE", "RD", 1);
        UserPrincipal mgr = new UserPrincipal(2L, "mgr_li", "李华", "MANAGER", "PROCUREMENT", 2);
        UserPrincipal admin = new UserPrincipal(3L, "fin_admin", "王强", "ADMIN", "FINANCE", 3);

        List<Map<String, Object>> empDocs = documentService.listVisibleDocuments(emp, null, null, null, null);
        List<Map<String, Object>> mgrDocs = documentService.listVisibleDocuments(mgr, null, null, null, null);
        List<Map<String, Object>> adminDocs = documentService.listVisibleDocuments(admin, null, null, null, null);

        assertThat(empDocs).hasSize(1);
        assertThat(empDocs.get(0).get("docCode")).isEqualTo("GOV-ADM-2026-01");
        assertThat(mgrDocs).hasSize(3);
        assertThat(adminDocs).hasSize(4);

        Map<String, Object> matrix = userAdminService.buildPermissionMatrix();
        assertThat((List<?>) matrix.get("documents")).hasSize(4);
        assertThat((List<?>) matrix.get("matrix")).hasSizeGreaterThanOrEqualTo(3);
    }

    @Test
    void testSessionPersistenceFeedbackAndAuditSync() {
        LoginRequest loginReq = new LoginRequest();
        loginReq.setUsername("emp_zhang");
        loginReq.setPassword("GovRag@2026");
        Map<String, Object> loginRes = authService.login(loginReq);
        assertThat(loginRes.get("token")).isNotNull();

        CitationDto citation = new CitationDto();
        citation.setDocId(1L);
        citation.setDocCode("GOV-ADM-2026-01");
        citation.setDocTitle("员工差旅费与日常报销管理办法（2026修订版）");
        citation.setArticleNo("第六条");
        citation.setScore(0.92);
        citation.setSnippet("一线城市不超过500元/人·天");

        Mockito.when(aiServiceClient.queryRag(anyString(), any(), anyString(), anyString(), any(), anyInt(), anyString(), anyList()))
                .thenReturn(new AiServiceClient.AiRagResult(
                        "policy_qa",
                        null,
                        "一线城市普通员工住宿上限为500元/天。",
                        "先核对第六条一线城市住宿限额",
                        "medium",
                        Map.of("promptTokens", 120, "completionTokens", 80, "reasoningTokens", 40, "totalTokens", 200, "estimatedCostCny", 0.0008),
                        false,
                        null,
                        "hybrid_rerank",
                        "local_extractive",
                        11,
                        0.92,
                        List.of(citation),
                        List.of(Map.of("step", "Pre-Filtering 混合检索", "status", "ok", "detail", "命中1条", "durationMs", 8))
                ));

        UserPrincipal emp = new UserPrincipal(1L, "emp_zhang", "张明", "EMPLOYEE", "RD", 1);
        QaAskRequest qaReq = new QaAskRequest();
        qaReq.setQuestion("我手机号13987654321，出差深圳住宿费上限多少？");
        CitationDto.QaAskResponse resp = qaService.ask(emp, qaReq);

        assertThat(resp.getSessionId()).isNotNull();
        assertThat(resp.getMessageId()).isNotNull();
        assertThat(resp.isDesensitized()).isTrue();
        assertThat(resp.getPipelineSteps()).hasSizeGreaterThanOrEqualTo(3);

        // 验证多会话持久化可读回
        List<Map<String, Object>> history = qaService.getSessionMessages(emp, resp.getSessionId());
        assertThat(history).hasSize(2);

        // 验证回答反馈同步沉淀至审计日志
        qaService.submitFeedback(emp, resp.getMessageId(), "UP", "条款精准");
        List<QaAuditLog> logs = auditLogMapper.selectList(null);
        QaAuditLog latest = logs.get(logs.size() - 1);
        assertThat(latest.getQuestionMasked()).doesNotContain("13987654321");
        assertThat(latest.getFeedback()).isEqualTo("UP");
        assertThat(latest.getFeedbackNote()).isEqualTo("条款精准");
    }
}
