package com.plab.backend.judgment;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface JudgmentAnalysisGateway {

    /**
     * In the caller's READ_COMMITTED transaction, lock the analysis_sessions row for analysisId
     * before reading report, submission, or review state. Hold this same lock for judgment,
     * review completion, and submission until the transaction finishes. Treat a fully reviewed
     * eligible equipment (seven of seven sensors) as locked when reading its state.
     * Empty means the analysis or equipment was not found.
     */
    Optional<AnalysisState> findForUpdate(long analysisId, long equipmentId, String sensorKey);

    /** Clear reviewed, reviewed_by, and reviewed_at in the caller's transaction. */
    void clearReview(long sensorResultId);

    /** Under the session lock, save the first review and return its time even on a repeat call. */
    LocalDateTime markReviewedIfNeeded(long sensorResultId, long reviewerId, LocalDateTime reviewedAt);

    /** Under the session lock, count sensors with results, including UNANALYZED and excluding excluded equipment. */
    ReviewProgress getReviewProgress(long analysisId);

    /** In READ_COMMITTED, lock the same analysis_sessions row used by findForUpdate before reading state. */
    Optional<SubmissionState> findSubmissionForUpdate(long analysisId);

    /** Under the caller's session lock, persist SUBMITTED and return the saved first submitter and time. */
    SubmittedAnalysis submit(long analysisId, long submittedBy, LocalDateTime submittedAt);

    /** Read report, review status, and saved explanations without taking the write lock. */
    Optional<JudgmentReport> findJudgmentReport(long analysisId);

    record AnalysisState(boolean reportOpen, boolean submitted, boolean equipmentReviewLocked,
                         Optional<SensorResult> sensor) {
    }

    record SensorResult(long id, String key, AiStatus aiStatus, boolean reviewed) {
    }

    record ReviewProgress(long reviewedSensorCount, long totalSensorCount, Set<Long> judgmentRequiredSensorIds) {
    }

    record SubmissionState(boolean reportOpen, Optional<SubmittedAnalysis> submitted) {
    }

    record SubmittedAnalysis(long submittedBy, LocalDateTime submittedAt) {
    }

    record JudgmentReport(boolean reportOpen, boolean submitted, List<ReportSensor> sensors) {
    }

    record ReportSensor(long sensorResultId, long equipmentId, String equipmentCode, String sensor,
                        AiStatus aiStatus, String unanalyzedReason, boolean reviewed, boolean excluded,
                        String aiExplanation, ExplanationStatus explanationStatus) {
    }

    enum ExplanationStatus {
        PENDING,
        SUCCESS,
        FAILED
    }

    enum AiStatus {
        NORMAL,
        ANOMALY,
        UNANALYZED
    }
}
