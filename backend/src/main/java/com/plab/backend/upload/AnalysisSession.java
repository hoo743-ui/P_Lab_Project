
package com.plab.backend.upload;

import com.plab.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;

@Getter
@Entity
@Table(name = "analysis_sessions")
public class AnalysisSession extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "session_id")
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "data_date", nullable = false, unique = true)
    private LocalDate dataDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "analyzed_by")
    private Long analyzedBy;

    @Column(name = "queued_at")
    private LocalDateTime queuedAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "analyzed_at")
    private LocalDateTime analyzedAt;

    @Column(name = "submitted_by")
    private Long submittedBy;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "failure_code", length = 50)
    private String failureCode;

    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;

    @Column(name = "failure_file_id")
    private Long failureFileId;

    @Column(name = "ai_summary", columnDefinition = "TEXT")
    private String aiSummary;

    @Enumerated(EnumType.STRING)
    @Column(name = "summary_status", nullable = false, length = 20)
    private SummaryStatus summaryStatus;

    protected AnalysisSession() {
    }

    private AnalysisSession(Long userId, LocalDate dataDate) {
        this.userId = userId;
        this.dataDate = dataDate;
        this.status = Status.UPLOADING;
        this.summaryStatus = SummaryStatus.PENDING;
    }

    public static AnalysisSession create(Long userId, LocalDate dataDate) {
        return new AnalysisSession(userId, dataDate);
    }

    // 분석 요청 및 대기 상태 변경
    public void queue(Long userId) {
        if (status != Status.UPLOADING && status != Status.FAILED) {
            throw new IllegalStateException("분석을 요청할 수 없는 상태입니다.");
        }

        this.status = Status.QUEUED;
        this.analyzedBy = userId;
        this.queuedAt = LocalDateTime.now();
        this.startedAt = null;
        this.analyzedAt = null;

        this.failureCode = null;
        this.failureReason = null;
        this.failureFileId = null;

        this.aiSummary = null;
        this.summaryStatus = SummaryStatus.PENDING;
    }

    // AI 분석 시작
    public void startAnalysis() {
        if (status != Status.QUEUED) {
            throw new IllegalStateException("분석 대기 상태가 아닙니다.");
        }

        this.status = Status.PROCESSING;
        this.startedAt = LocalDateTime.now();
    }

    // AI 분석 완료 및 판정 단계 이동
    public void completeAnalysis() {
        if (status != Status.PROCESSING) {
            throw new IllegalStateException("분석 진행 상태가 아닙니다.");
        }

        this.status = Status.JUDGING;
        this.analyzedAt = LocalDateTime.now();
    }

    // 분석 실패 처리
    public void failAnalysis(
        String failureCode,
        String failureReason,
        Long failureFileId
    ) {
        if (status != Status.PROCESSING && status != Status.QUEUED) {
            throw new IllegalStateException("분석 실패를 처리할 수 없는 상태입니다.");
        }

        this.status = Status.FAILED;
        this.failureCode = failureCode;
        this.failureReason = failureReason;
        this.failureFileId = failureFileId;
    }

    // 관리자에게 분석 결과 전송
    public void submit(Long userId) {
        submit(userId, LocalDateTime.now());
    }

    public void submit(Long userId, LocalDateTime submittedAt) {
        if (status != Status.JUDGING) {
            throw new IllegalStateException(
                "결과를 전송할 수 없는 상태입니다."
            );
        }

        this.status = Status.SUBMITTED;

        if (this.submittedAt == null) {
            this.submittedBy = userId;
            this.submittedAt = submittedAt;
        }
    }

    // AI 종합 설명 생성 성공
    public void completeSummary(String summary) {
        this.aiSummary = summary;
        this.summaryStatus = SummaryStatus.SUCCESS;
    }

    // AI 종합 설명 생성 실패
    public void failSummary() {
        this.summaryStatus = SummaryStatus.FAILED;
    }


    public enum Status {
        UPLOADING,
        QUEUED,
        PROCESSING,
        JUDGING,
        SUBMITTED,
        FAILED
    }

    public enum SummaryStatus {
        PENDING,
        SUCCESS,
        FAILED
    }
}
