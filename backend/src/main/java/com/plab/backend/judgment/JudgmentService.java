package com.plab.backend.judgment;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AiStatus;
import com.plab.backend.judgment.dto.SaveJudgmentResponse;
import com.plab.backend.judgment.dto.SaveJudgmentResponse.Result;
import com.plab.backend.user.User;
import com.plab.backend.user.UserService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class JudgmentService {

    private final JudgmentRepository judgmentRepository;
    private final UserService userService;
    private final Optional<JudgmentAnalysisGateway> analysisGateway;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SaveJudgmentResponse save(long analysisId, long equipmentId, String sensorKey,
                                     Judgment.Decision decision, String actorEmail) {
        var gateway = analysisGateway.orElseThrow(
                () -> new BusinessException(JudgmentErrorCode.ANALYSIS_UNAVAILABLE));
        var actor = userService.me(actorEmail).user();
        var analysis = gateway.findForUpdate(analysisId, equipmentId, sensorKey)
                .orElseThrow(() -> new BusinessException(JudgmentErrorCode.ANALYSIS_SENSOR_NOT_FOUND));
        if (!analysis.reportOpen()) {
            throw new BusinessException(JudgmentErrorCode.ANALYSIS_NOT_COMPLETED);
        }
        var sensor = analysis.sensor()
                .orElseThrow(() -> new BusinessException(JudgmentErrorCode.ANALYSIS_SENSOR_NOT_FOUND));
        if (sensor.aiStatus() == AiStatus.UNANALYZED) {
            throw new BusinessException(JudgmentErrorCode.SENSOR_UNANALYZED);
        }

        boolean fieldUser = actor.role() == User.Role.USER;
        if (fieldUser && analysis.submitted()) {
            throw new BusinessException(JudgmentErrorCode.SUBMISSION_LOCKED);
        }
        if (fieldUser && analysis.equipmentReviewLocked()) {
            throw new BusinessException(JudgmentErrorCode.EQUIPMENT_REVIEW_LOCKED);
        }
        if (!fieldUser && !analysis.submitted()) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        var existing = judgmentRepository.findBySensorResultId(sensor.id());
        if (!fieldUser && existing.isEmpty()) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        boolean resetReview = fieldUser && existing.map(judgment -> judgment.getJudgment() != decision).orElse(true);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
        var judgment = existing.orElseGet(() -> Judgment.create(sensor.id(), actor.id(), decision, now));
        if (existing.isPresent()) {
            judgment.update(actor.id(), decision, now);
        }
        var saved = judgmentRepository.save(judgment);
        if (resetReview) {
            gateway.clearReview(sensor.id());
        }

        return new SaveJudgmentResponse(analysisId, equipmentId, sensor.key(), sensor.aiStatus(), saved.getId(),
                saved.getJudgment(), compare(sensor.aiStatus(), decision), !resetReview && sensor.reviewed(),
                new SaveJudgmentResponse.Judge(actor.id(), actor.name(), actor.role().name()),
                saved.getJudgedAt().toInstant(ZoneOffset.UTC));
    }

    @Transactional(readOnly = true)
    public Map<Long, JudgmentSummary> findSummariesByIds(Collection<Long> judgmentIds) {
        if (judgmentIds.isEmpty()) {
            return Map.of();
        }
        return judgmentRepository.findAllById(judgmentIds).stream()
                .collect(Collectors.toUnmodifiableMap(Judgment::getId,
                        judgment -> new JudgmentSummary(judgment.getSensorResultId(), judgment.getJudgment())));
    }

    public record JudgmentSummary(Long sensorResultId, Judgment.Decision decision) {
    }

    static Result compare(AiStatus aiStatus, Judgment.Decision decision) {
        boolean actualAnomaly = decision == Judgment.Decision.ACTUAL_ANOMALY;
        return switch (aiStatus) {
            case ANOMALY -> actualAnomaly ? Result.TRUE_POSITIVE : Result.FALSE_POSITIVE;
            case NORMAL -> actualAnomaly ? Result.FALSE_NEGATIVE : Result.TRUE_NEGATIVE;
            case UNANALYZED -> throw new BusinessException(JudgmentErrorCode.SENSOR_UNANALYZED);
        };
    }
}
