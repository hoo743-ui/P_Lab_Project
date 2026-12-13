package com.plab.backend.inspection;

import com.plab.backend.analysis.AnalysisQueryService;
import com.plab.backend.analysis.InspectionSensorDetail;
import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.judgment.JudgmentService;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class InspectionAnalysisLookup implements InspectionRequestCreationLookup, InspectionRequestLookup {

    private final JudgmentService judgments;
    private final AnalysisQueryService analysis;

    @Override
    public Optional<AnalysisSubmission> findAnalysis(long analysisId) {
        try {
            return Optional.of(new AnalysisSubmission(analysis.getDetail(analysisId).submitted()));
        } catch (BusinessException exception) {
            if (exception.getErrorCode() == CommonErrorCode.NOT_FOUND) {
                throw new BusinessException(InspectionRequestErrorCode.ANALYSIS_NOT_FOUND);
            }
            throw exception;
        }
    }

    @Override
    public Map<Long, JudgmentTarget> findJudgments(Collection<Long> judgmentIds) {
        return withSensorDetails(judgmentIds, (summary, sensor) ->
                new JudgmentTarget(sensor.analysisId(), sensor.equipmentId(), sensor.sensorKey(),
                        Decision.valueOf(summary.decision().name())));
    }

    @Override
    public Map<Long, JudgmentContext> findByJudgmentIds(Collection<Long> judgmentIds) {
        return withSensorDetails(judgmentIds, (summary, sensor) ->
                new JudgmentContext(sensor.analysisId(), sensor.equipmentId(), sensor.sensorKey(),
                        sensor.healthIndex(), Condition.valueOf(sensor.riskLevel())));
    }

    private <T> Map<Long, T> withSensorDetails(Collection<Long> judgmentIds,
            BiFunction<JudgmentService.JudgmentSummary, InspectionSensorDetail, T> mapper) {
        var summaries = judgments.findSummariesByIds(judgmentIds);
        if (summaries.isEmpty()) {
            return Map.of();
        }

        var sensorIds = summaries.values().stream()
                .map(JudgmentService.JudgmentSummary::sensorResultId)
                .distinct().toList();
        var detailsById = analysis.findInspectionSensorDetailsByIds(sensorIds).stream()
                .collect(Collectors.toMap(InspectionSensorDetail::sensorResultId, Function.identity()));

        Map<Long, T> results = new HashMap<>();
        summaries.forEach((judgmentId, summary) -> {
            var sensor = detailsById.get(summary.sensorResultId());
            if (sensor != null) {
                results.put(judgmentId, mapper.apply(summary, sensor));
            }
        });
        return Map.copyOf(results);
    }
}
