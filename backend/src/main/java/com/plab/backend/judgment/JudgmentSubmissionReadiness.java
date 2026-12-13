package com.plab.backend.judgment;

import com.plab.backend.judgment.JudgmentAnalysisGateway.ReviewProgress;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class JudgmentSubmissionReadiness {

    private final JudgmentRepository judgments;

    Optional<JudgmentErrorCode> blockingError(ReviewProgress progress) {
        if (progress.totalSensorCount() == 0) {
            return Optional.of(JudgmentErrorCode.ANALYSIS_NOT_COMPLETED);
        }
        var requiredIds = progress.judgmentRequiredSensorIds();
        if (!requiredIds.isEmpty() && judgments.countBySensorResultIdIn(requiredIds) != requiredIds.size()) {
            return Optional.of(JudgmentErrorCode.JUDGMENTS_INCOMPLETE);
        }
        if (progress.reviewedSensorCount() != progress.totalSensorCount()) {
            return Optional.of(JudgmentErrorCode.EQUIPMENT_REVIEW_INCOMPLETE);
        }
        return Optional.empty();
    }
}
