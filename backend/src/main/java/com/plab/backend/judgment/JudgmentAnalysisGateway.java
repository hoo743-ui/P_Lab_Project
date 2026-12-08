package com.plab.backend.judgment;

import java.util.Optional;

public interface JudgmentAnalysisGateway {

    /**
     * Called in the judgment transaction. Hold the locks shared with review completion,
     * submission, and concurrent writes until the transaction finishes.
     * Empty means the analysis or equipment was not found.
     */
    Optional<AnalysisState> findForUpdate(long analysisId, long equipmentId, String sensorKey);

    /** Clear reviewed, reviewed_by, and reviewed_at in the caller's transaction. */
    void clearReview(long sensorResultId);

    record AnalysisState(boolean reportOpen, boolean submitted, boolean equipmentReviewLocked,
                         Optional<SensorResult> sensor) {
    }

    record SensorResult(long id, String key, AiStatus aiStatus, boolean reviewed) {
    }

    enum AiStatus {
        NORMAL,
        ANOMALY,
        UNANALYZED
    }
}
