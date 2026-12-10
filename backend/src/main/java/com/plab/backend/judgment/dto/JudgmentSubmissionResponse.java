package com.plab.backend.judgment.dto;

import com.plab.backend.judgment.dto.JudgmentListResponse.SubmissionStatus;
import java.time.Instant;

public record JudgmentSubmissionResponse(
        long analysisId, SubmissionStatus submissionStatus, SubmittedBy submittedBy, Instant submittedAt
) {
    public record SubmittedBy(long id, String name) {
    }
}
