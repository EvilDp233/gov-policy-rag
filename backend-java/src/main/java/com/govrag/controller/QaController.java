package com.govrag.controller;

import com.govrag.common.ApiResponse;
import com.govrag.dto.CitationDto;
import com.govrag.dto.QaAskRequest;
import com.govrag.security.UserPrincipal;
import com.govrag.service.QaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "合规智能问答与会话")
public class QaController {

    private final QaService qaService;

    public QaController(QaService qaService) {
        this.qaService = qaService;
    }

    @PostMapping("/qa/ask")
    @Operation(summary = "发起合规制度问答（限流 + PII脱敏 + 多轮消解 + RBAC前置过滤 + 原文溯源 + 审计落库）")
    public ApiResponse<CitationDto.QaAskResponse> ask(
            @AuthenticationPrincipal UserPrincipal user,
            @Valid @RequestBody QaAskRequest req
    ) {
        return ApiResponse.ok(qaService.ask(user, req));
    }

    @PostMapping(path = "/qa/ask/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "SSE 双流式合规问答（实时流式推送深度思考链 + 逐字正文 + 原文溯源）")
    public SseEmitter askStream(
            @AuthenticationPrincipal UserPrincipal user,
            @Valid @RequestBody QaAskRequest req
    ) {
        return qaService.askStream(user, req);
    }

    @PostMapping("/qa/messages/{id}/feedback")
    @Operation(summary = "提交回答质量反馈（👍/👎 + 纠错原因）并同步沉淀至审计日志")
    public ApiResponse<Map<String, Object>> feedback(
            @AuthenticationPrincipal UserPrincipal user,
            @PathVariable Long id,
            @RequestBody Map<String, String> body
    ) {
        return ApiResponse.ok(qaService.submitFeedback(user, id, body.get("feedback"), body.get("note")));
    }

    @GetMapping("/sessions")
    @Operation(summary = "获取当前用户的持久化合规会话列表")
    public ApiResponse<List<Map<String, Object>>> listSessions(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(qaService.listSessions(user));
    }

    @PostMapping("/sessions")
    @Operation(summary = "新建空白合规会话")
    public ApiResponse<Map<String, Object>> createSession(
            @AuthenticationPrincipal UserPrincipal user,
            @RequestBody(required = false) Map<String, String> body
    ) {
        String title = body != null ? body.get("title") : null;
        return ApiResponse.ok(qaService.createSession(user, title));
    }

    @GetMapping("/sessions/{id}/messages")
    @Operation(summary = "加载指定会话的完整历史对话记录")
    public ApiResponse<List<Map<String, Object>>> sessionMessages(
            @AuthenticationPrincipal UserPrincipal user,
            @PathVariable Long id
    ) {
        return ApiResponse.ok(qaService.getSessionMessages(user, id));
    }

    @DeleteMapping("/sessions/{id}")
    @Operation(summary = "删除指定会话及其消息")
    public ApiResponse<Map<String, Object>> deleteSession(
            @AuthenticationPrincipal UserPrincipal user,
            @PathVariable Long id
    ) {
        qaService.deleteSession(user, id);
        return ApiResponse.ok(Map.of("deletedSessionId", id));
    }
}
