package com.plab.backend.judgment.dto;

import com.plab.backend.judgment.Judgment;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AiStatus;
import java.time.Instant;

public record SaveJudgmentResponse(
        long analysisId, long equipmentId, String sensor, AiStatus aiStatus, long judgmentId,
        Judgment.Decision judgment, Result result, boolean reviewed, Judge judgedBy, Instant judgedAt
) {
    public enum Result {
        TRUE_POSITIVE,
        FALSE_POSITIVE,
        FALSE_NEGATIVE,
        TRUE_NEGATIVE
    }

    public record Judge(long id, String name, String role) {
    }
}
