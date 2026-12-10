package com.plab.backend.judgment.dto;

import com.plab.backend.judgment.Judgment;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AiStatus;
import com.plab.backend.judgment.JudgmentAnalysisGateway.ExplanationStatus;
import java.time.Instant;
import java.util.List;

public record JudgmentListResponse(
        long analysisId, SubmissionStatus submissionStatus, long totalSensorCount, long reviewedSensorCount,
        long pendingJudgmentCount, boolean canSubmit, List<Item> items
) {
    public enum SubmissionStatus {
        DRAFT,
        SUBMITTED
    }

    public record Item(
            long equipmentId, String equipmentCode, String sensor, String sensorType, int displayOrder,
            AiStatus aiStatus, String unanalyzedReason, Long judgmentId, Judgment.Decision judgment,
            SaveJudgmentResponse.Result result, boolean reviewed, SaveJudgmentResponse.Judge judgedBy, Instant judgedAt,
            boolean inspectionRequested, boolean canRequestInspection, String aiExplanation,
            ExplanationStatus explanationStatus
    ) {
    }
}
