package com.plab.backend.user;

import com.plab.backend.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements ErrorCode {

    EMAIL_DUPLICATED(HttpStatus.CONFLICT, "user_email_duplicated", "이미 가입된 이메일입니다"),
    ALREADY_AUTHENTICATED(HttpStatus.CONFLICT, "user_already_authenticated", "이미 로그인한 상태입니다"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "user_invalid_credentials", "이메일 또는 비밀번호가 올바르지 않습니다"),
    LOGIN_ROLE_MISMATCH(HttpStatus.FORBIDDEN, "user_login_role_mismatch", "선택한 로그인 유형이 계정의 역할과 일치하지 않습니다");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
