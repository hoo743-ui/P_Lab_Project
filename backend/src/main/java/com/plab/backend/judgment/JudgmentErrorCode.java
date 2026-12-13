package com.plab.backend.judgment;

import com.plab.backend.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum JudgmentErrorCode implements ErrorCode {

    ANALYSIS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "judgment_analysis_unavailable", "분석 연동을 사용할 수 없습니다"),
    ANALYSIS_NOT_FOUND(HttpStatus.NOT_FOUND, "analysis_not_found", "분석 결과를 찾을 수 없습니다"),
    ANALYSIS_SENSOR_NOT_FOUND(HttpStatus.NOT_FOUND, "analysis_sensor_not_found", "해당 센서의 분석 결과가 없습니다"),
    ANALYSIS_NOT_COMPLETED(HttpStatus.CONFLICT, "analysis_not_completed", "분석 결과가 아직 공개되지 않았습니다"),
    SUBMISSION_LOCKED(HttpStatus.CONFLICT, "judgment_submission_locked", "전송한 분석의 판정이나 확인 상태는 변경할 수 없습니다"),
    JUDGMENTS_INCOMPLETE(HttpStatus.CONFLICT, "judgments_incomplete", "해당 센서의 현장 판정을 먼저 저장해 주세요."),
    EQUIPMENT_REVIEW_INCOMPLETE(HttpStatus.CONFLICT, "equipment_review_incomplete", "확인하지 않은 센서가 남아 있습니다"),
    EQUIPMENT_REVIEW_LOCKED(HttpStatus.CONFLICT, "judgment_equipment_review_locked", "확인이 완료된 호기는 판정을 수정할 수 없습니다"),
    SENSOR_UNANALYZED(HttpStatus.CONFLICT, "judgment_sensor_unanalyzed", "미분석 센서는 판정할 수 없습니다. 센서 확인 완료를 진행해 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
