
package com.plab.backend.analysis;

import com.plab.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import com.plab.backend.global.client.AiPredictResult;

@Getter
@Entity
@Table(name = "analysis_results")
public class AnalysisResult extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "result_id")
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Column(name = "file_id", nullable = false)
    private Long fileId;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "ai_status", length = 30)
    private String aiStatus;

    @Column(name = "data_status", length = 30)
    private String dataStatus;

    @Column(name = "bundle_version", length = 100)
    private String bundleVersion;

    @Column(name = "health_index", precision = 5, scale = 2)
    private BigDecimal healthIndex;

    @Column(name = "risk_level", length = 20)
    private String riskLevel;

    @Column(name = "alarm_hours")
    private Double alarmHours;

    @Column(name = "judged_hours")
    private Double judgedHours;

    @Column(name = "frozen_hours")
    private Double frozenHours;

    @Column(name = "alarm_ratio")
    private Double alarmRatio;

    @Column(name = "peak_score")
    private Double peakScore;

    @Column(name = "alarm_threshold")
    private Double alarmThreshold;

    @Column(name = "warning_minutes")
    private Integer warningMinutes;

    @Column(name = "danger_minutes")
    private Integer dangerMinutes;

    @Column(name = "ai_explanation", columnDefinition = "TEXT")
    private String aiExplanation;

    @Column(name = "explanation_status", nullable = false, length = 20)
    private String explanationStatus;

    @Column(name = "error_code", length = 50)
    private String errorCode;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "failed_file_id")
    private Long failedFileId;

    @Column(name = "failed_upload_version")
    private Integer failedUploadVersion;

    @Column(name = "failure_reason", length = 50)
    private String failureReason;

    @Column(name = "unanalyzed_reason", length = 50)
    private String unanalyzedReason;

    protected AnalysisResult() {
    }

    private AnalysisResult(
        Long sessionId,
        Long equipmentId,
        Long fileId
    ) {
        this.sessionId = sessionId;
        this.equipmentId = equipmentId;
        this.fileId = fileId;
        this.status = "QUEUED";
        this.explanationStatus = "PENDING";
    }

    public static AnalysisResult create(
        Long sessionId,
        Long equipmentId,
        Long fileId
    ) {
        return new AnalysisResult(
            sessionId,
            equipmentId,
            fileId
        );
    }

    // 분석 시작
    public void startAnalysis() {
        if (!"QUEUED".equals(this.status)) {
            throw new IllegalStateException(
                "분석 대기 상태가 아닙니다."
            );
        }

        this.status = "PROCESSING";
    }

    // AI 분석 결과 저장
    public void completeAnalysis(AiPredictResult result) {
        if (!"PROCESSING".equals(this.status)) {
            throw new IllegalStateException(
                "분석 진행 상태가 아닙니다."
            );
        }

        this.aiStatus = result.status();
        this.dataStatus = result.dataStatus();
        this.bundleVersion = result.bundleVersion();

        this.healthIndex = result.healthIndex() == null
            ? null
            : BigDecimal.valueOf(result.healthIndex());

        this.riskLevel = result.level();
        this.alarmHours = result.alarmHours();
        this.judgedHours = result.judgedHours();
        this.frozenHours = result.frozenHours();
        this.alarmRatio = result.alarmRatio();
        this.peakScore = result.peakScore();
        this.alarmThreshold = result.threshold();
        this.failureReason = result.failureReason();

        this.unanalyzedReason =
            "UNANALYZED".equals(result.level())
                ? result.failureReason()
                : null;

        this.errorCode = null;
        this.errorMessage = null;
        this.failedFileId = null;
        this.failedUploadVersion = null;

        this.status = "COMPLETED";
    }

    // 분석 실패 처리
    public void failAnalysis(
        String errorCode,
        String errorMessage,
        Long failedFileId,
        int failedUploadVersion
    ) {
        this.status = "FAILED";
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.failedFileId = failedFileId;
        this.failedUploadVersion = failedUploadVersion;
    }

    // 재분석 대기 상태 설정
    public void queueRetry(Long fileId) {
        if (!"FAILED".equals(this.status)) {
            throw new IllegalStateException(
                "실패한 분석만 재시도할 수 있습니다."
            );
        }

        this.fileId = fileId;
        this.status = "QUEUED";

        this.aiExplanation = null;
        this.explanationStatus = "PENDING";
    }

    // AI 설명 생성 성공
    public void completeExplanation(String explanation) {
        this.aiExplanation = explanation;
        this.explanationStatus = "SUCCESS";
    }

    // AI 설명 생성 실패
    public void failExplanation() {
        this.aiExplanation = null;
        this.explanationStatus = "FAILED";
    }

}
