package com.plab.backend.user;

import com.plab.backend.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements ErrorCode {

    EMAIL_DUPLICATED(HttpStatus.CONFLICT, "user_email_duplicated", "이미 가입된 이메일입니다"),
    ALREADY_AUTHENTICATED(HttpStatus.CONFLICT, "user_already_authenticated", "이미 로그인한 상태입니다");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
