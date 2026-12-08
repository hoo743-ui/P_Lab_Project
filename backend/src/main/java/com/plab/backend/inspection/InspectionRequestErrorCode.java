package com.plab.backend.inspection;

import com.plab.backend.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum InspectionRequestErrorCode implements ErrorCode {

    NOT_FOUND(HttpStatus.NOT_FOUND, "inspection_request_not_found", "점검·정비 요청을 찾을 수 없습니다");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
