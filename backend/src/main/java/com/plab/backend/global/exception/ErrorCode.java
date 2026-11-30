package com.plab.backend.global.exception;

import org.springframework.http.HttpStatus;

/**
 * 오류 코드 목록. 응답은 { "error": { "code", "message" } }.
 * 기능별 코드가 필요하면 여기에 추가한다 (공용 파일이라 작은 PR로).
 */
public enum ErrorCode {

    INVALID_INPUT(HttpStatus.BAD_REQUEST, "invalid_input", "입력값이 올바르지 않습니다"),
    CSV_INVALID(HttpStatus.BAD_REQUEST, "csv_invalid", "CSV 형식이 올바르지 않습니다"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "unauthorized", "로그인이 필요합니다"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "forbidden", "권한이 없습니다"),
    CSRF_INVALID(HttpStatus.FORBIDDEN, "csrf_invalid", "CSRF 토큰이 없거나 올바르지 않습니다"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "not_found", "대상을 찾을 수 없습니다"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "method_not_allowed", "지원하지 않는 요청 방식입니다"),
    CONFLICT(HttpStatus.CONFLICT, "conflict", "이미 존재하거나 처리할 수 없는 상태입니다"),
    PAYLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "payload_too_large", "파일이 너무 큽니다"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", "서버 오류가 발생했습니다"),
    AI_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "ai_unavailable", "AI 서버에 연결할 수 없습니다");

    private final HttpStatus status;
    private final String code;
    private final String message;

    ErrorCode(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}