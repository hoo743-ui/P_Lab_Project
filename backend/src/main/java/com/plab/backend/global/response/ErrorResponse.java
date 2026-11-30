package com.plab.backend.global.response;

/**
 * 오류 응답 공통 형식: { "error": { "code": ..., "message": ... } }
 * error 안의 필드는 팀 공통 정책에 맞춰 조정한다.
 */
public record ErrorResponse(ErrorBody error) {

    public record ErrorBody(String code, String message) {
    }

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(new ErrorBody(code, message));
    }
}
