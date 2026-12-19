package com.govrag.controller;

import com.govrag.common.ApiResponse;
import com.govrag.dto.CitationDto;
import com.govrag.dto.QaAskRequest;
import com.govrag.security.UserPrincipal;
import com.govrag.service.QaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/qa")
@Tag(name = "合规智能问答")
public class QaController {

    private final QaService qaService;

    public QaController(QaService qaService) {
        this.qaService = qaService;
    }

    @PostMapping("/ask")
    @Operation(summary = "发起合规制度问答（限流 + PII脱敏 + RBAC前置过滤 + 原文溯源 + 审计落库）")
    public ApiResponse<CitationDto.QaAskResponse> ask(
            @AuthenticationPrincipal UserPrincipal user,
            @Valid @RequestBody QaAskRequest req
    ) {
        return ApiResponse.ok(qaService.ask(user, req));
    }
}
