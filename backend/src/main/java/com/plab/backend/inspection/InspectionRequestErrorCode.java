package com.plab.backend.inspection;

import com.plab.backend.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum InspectionRequestErrorCode implements ErrorCode {

    NOT_FOUND(HttpStatus.NOT_FOUND, "inspection_request_not_found", "점검·정비 요청을 찾을 수 없습니다"),
    ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "inspection_item_not_found", "점검 요청 항목을 찾을 수 없습니다"),
    CHECK_LOCKED(HttpStatus.CONFLICT, "inspection_check_locked", "정비 기록이 있는 점검 항목은 확인을 취소할 수 없습니다"),
    REQUEST_COMPLETED(HttpStatus.CONFLICT, "inspection_request_completed", "정비 기록 접수가 마감되었습니다"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "unsupported_media_type", "JSON 요청만 지원합니다"),
    JUDGMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "judgment_not_found", "점검할 센서 판정을 찾을 수 없습니다"),
    ANALYSIS_NOT_FOUND(HttpStatus.NOT_FOUND, "analysis_not_found", "분석을 찾을 수 없습니다"),
    ALREADY_REQUESTED(HttpStatus.CONFLICT, "inspection_already_requested", "이미 점검 지시를 보낸 호기가 포함되어 있습니다"),
    ANALYSIS_NOT_SUBMITTED(HttpStatus.CONFLICT, "analysis_not_submitted", "관리자에게 전송되지 않은 분석입니다");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
