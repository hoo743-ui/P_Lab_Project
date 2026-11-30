package com.plab.backend.global.response;

/**
 * 성공 응답 공통 형식: { "data": ... }
 */
public record ApiResponse<T>(T data) {

    public static <T> ApiResponse<T> of(T data) {
        return new ApiResponse<>(data);
    }
}
