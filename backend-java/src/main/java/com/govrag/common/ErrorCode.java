package com.govrag.common;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    BAD_REQUEST(40001, HttpStatus.BAD_REQUEST, "请求参数校验失败"),
    UNAUTHORIZED(40101, HttpStatus.UNAUTHORIZED, "未登录或登录令牌已失效"),
    FORBIDDEN(40301, HttpStatus.FORBIDDEN, "权限不足，禁止访问该资源"),
    NOT_FOUND(40401, HttpStatus.NOT_FOUND, "请求资源不存在"),
    RATE_LIMITED(42901, HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁，请稍后再试"),
    INTERNAL_ERROR(50001, HttpStatus.INTERNAL_SERVER_ERROR, "服务内部异常"),
    AI_SERVICE_UNAVAILABLE(50301, HttpStatus.SERVICE_UNAVAILABLE, "AI 检索引擎暂不可用，请检查 Python 服务状态");

    private final int code;
    private final HttpStatus httpStatus;
    private final String defaultMessage;

    ErrorCode(int code, HttpStatus httpStatus, String defaultMessage) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }

    public int getCode() {
        return code;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
