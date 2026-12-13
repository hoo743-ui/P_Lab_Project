package com.plab.backend.inspection;

import com.plab.backend.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum MaintenanceRecordErrorCode implements ErrorCode {

    RECORD_NOT_FOUND(HttpStatus.NOT_FOUND, "maintenance_record_not_found", "정비 기록을 찾을 수 없습니다"),
    RECORD_NOT_EDITABLE(HttpStatus.CONFLICT, "maintenance_record_not_editable", "수정할 수 없는 정비 기록입니다"),
    INVALID_RECORD_STATUS(HttpStatus.CONFLICT, "invalid_record_status", "검토 대기 상태인 기록만 확정할 수 있습니다"),
    VERSION_CONFLICT(HttpStatus.CONFLICT, "version_conflict", "다른 요청으로 기록이 변경되었습니다. 최신 내용을 확인한 후 다시 시도해 주세요."),
    ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "inspection_item_not_found", "점검 요청 항목을 찾을 수 없습니다"),
    CHECK_INCOMPLETE(HttpStatus.CONFLICT, "equipment_check_incomplete", "점검 항목의 현장 확인이 필요합니다"),
    REQUEST_COMPLETED(HttpStatus.CONFLICT, "inspection_request_completed", "정비 기록 접수가 마감되었습니다"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "unsupported_media_type", "JSON 요청만 지원합니다");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
