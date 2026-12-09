
package com.plab.backend.analysis;

import com.plab.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;

@Getter
@Entity
@Table(name = "sensor_results")
public class SensorResult extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "sensor_result_id")
    private Long id;

    @Column(name = "result_id", nullable = false)
    private Long resultId;

    @Column(name = "sensor_name", nullable = false, length = 100)
    private String sensorName;

    @Column(name = "ai_status", nullable = false, length = 20)
    private String aiStatus;

    @Column(name = "ai_alarm_minutes")
    private Double aiAlarmMinutes;

    @Column(name = "ai_failure_reason", length = 50)
    private String aiFailureReason;

    @Column(nullable = false)
    private boolean reviewed;

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "ai_explanation", columnDefinition = "TEXT")
    private String aiExplanation;

    @Column(name = "explanation_status", nullable = false, length = 20)
    private String explanationStatus;

    protected SensorResult() {
    }

    private SensorResult(
        Long resultId,
        String sensorName,
        String aiStatus,
        Double aiAlarmMinutes,
        String aiFailureReason
    ) {
        this.resultId = resultId;
        this.sensorName = sensorName;
        this.aiStatus = aiStatus;
        this.aiAlarmMinutes = aiAlarmMinutes;
        this.aiFailureReason = aiFailureReason;
        this.reviewed = false;
        this.explanationStatus = "PENDING";
    }

    public static SensorResult create(
        Long resultId,
        String sensorName,
        String aiStatus,
        Double aiAlarmMinutes,
        String aiFailureReason
    ) {
        return new SensorResult(
            resultId,
            sensorName,
            aiStatus,
            aiAlarmMinutes,
            aiFailureReason
        );
    }

    // 센서 확인 완료
    public void completeReview(Long userId) {
        completeReview(userId, LocalDateTime.now());
    }

    public void completeReview(Long userId, LocalDateTime reviewedAt) {
        this.reviewed = true;
        this.reviewedBy = userId;
        this.reviewedAt = reviewedAt;
    }

    // 센서 확인 초기화
    public void resetReview() {
        this.reviewed = false;
        this.reviewedBy = null;
        this.reviewedAt = null;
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

    // AI 설명 생성 상태 초기화
    public void resetExplanation() {
        this.aiExplanation = null;
        this.explanationStatus = "PENDING";
    }
}
