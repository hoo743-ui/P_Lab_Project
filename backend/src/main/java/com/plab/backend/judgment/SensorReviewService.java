package com.plab.backend.judgment;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AiStatus;
import com.plab.backend.judgment.dto.SensorReviewResponse;
import com.plab.backend.user.User;
import com.plab.backend.user.UserService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SensorReviewService {

    private final JudgmentRepository judgments;
    private final UserService userService;
    private final Optional<JudgmentAnalysisGateway> analysisGateway;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SensorReviewResponse review(long analysisId, long equipmentId, String sensorKey, String actorEmail) {
        var gateway = analysisGateway.orElseThrow(
                () -> new BusinessException(JudgmentErrorCode.ANALYSIS_UNAVAILABLE));
        var actor = userService.me(actorEmail).user();
        if (actor.role() != User.Role.USER) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        var analysis = gateway.findForUpdate(analysisId, equipmentId, sensorKey)
                .orElseThrow(() -> new BusinessException(JudgmentErrorCode.ANALYSIS_SENSOR_NOT_FOUND));
        if (!analysis.reportOpen()) {
            throw new BusinessException(JudgmentErrorCode.ANALYSIS_NOT_COMPLETED);
        }
        var sensor = analysis.sensor()
                .orElseThrow(() -> new BusinessException(JudgmentErrorCode.ANALYSIS_SENSOR_NOT_FOUND));
        if (analysis.submitted()) {
            throw new BusinessException(JudgmentErrorCode.SUBMISSION_LOCKED);
        }
        if (sensor.aiStatus() != AiStatus.UNANALYZED && judgments.findBySensorResultId(sensor.id()).isEmpty()) {
            throw new BusinessException(JudgmentErrorCode.JUDGMENTS_INCOMPLETE);
        }

        var now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
        var reviewedAt = gateway.markReviewedIfNeeded(sensor.id(), actor.id(), now);
        var progress = gateway.getReviewProgress(analysisId);
        var requiredIds = progress.judgmentRequiredSensorIds();
        boolean canSubmit = progress.totalSensorCount() > 0
                && progress.reviewedSensorCount() == progress.totalSensorCount()
                && (requiredIds.isEmpty() || judgments.countBySensorResultIdIn(requiredIds) == requiredIds.size());
        return new SensorReviewResponse(analysisId, equipmentId, sensor.key(), true, reviewedAt.toInstant(ZoneOffset.UTC),
                progress.reviewedSensorCount(), progress.totalSensorCount(), canSubmit);
    }
}
