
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
