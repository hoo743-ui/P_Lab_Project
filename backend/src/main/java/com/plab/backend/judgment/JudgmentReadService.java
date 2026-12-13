package com.plab.backend.judgment;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AiStatus;
import com.plab.backend.judgment.JudgmentAnalysisGateway.ExplanationStatus;
import com.plab.backend.judgment.JudgmentAnalysisGateway.ReportSensor;
import com.plab.backend.judgment.JudgmentInspectionLookup.InspectionState;
import com.plab.backend.judgment.dto.JudgmentListResponse;
import com.plab.backend.judgment.dto.JudgmentListResponse.SubmissionStatus;
import com.plab.backend.judgment.dto.SaveJudgmentResponse.Judge;
import com.plab.backend.user.User;
import com.plab.backend.user.UserService;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JudgmentReadService {

    private static final List<String> SENSOR_ORDER = List.of(
            "TP2", "TP3", "H1", "DV_pressure", "Reservoirs", "Oil_temperature", "Motor_current");

    private final JudgmentRepository judgments;
    private final UserService users;
    private final Optional<JudgmentAnalysisGateway> analysisGateway;
    private final Optional<JudgmentInspectionLookup> inspectionLookup;

    public JudgmentListResponse list(long analysisId, String actorEmail) {
        var analysis = analysisGateway.orElseThrow(JudgmentReadService::unavailable);
        var inspections = inspectionLookup.orElseThrow(JudgmentReadService::unavailable);
        User.Role role = users.me(actorEmail).user().role();
        var report = analysis.findJudgmentReport(analysisId)
                .orElseThrow(() -> new BusinessException(JudgmentErrorCode.ANALYSIS_NOT_FOUND));
        if (!report.reportOpen()) {
            throw new BusinessException(JudgmentErrorCode.ANALYSIS_NOT_COMPLETED);
        }

        var sensors = report.sensors().stream().filter(sensor -> !sensor.excluded())
                .sorted(Comparator.comparingLong(ReportSensor::equipmentId)
                        .thenComparingInt(sensor -> displayOrder(sensor.sensor())))
                .toList();
        var analyzableIds = sensors.stream().filter(sensor -> sensor.aiStatus() != AiStatus.UNANALYZED)
                .map(ReportSensor::sensorResultId).collect(Collectors.toSet());
        Map<Long, Judgment> bySensor = analyzableIds.isEmpty() ? Map.of()
                : judgments.findBySensorResultIdIn(analyzableIds).stream()
                        .collect(Collectors.toMap(Judgment::getSensorResultId, Function.identity()));
        var judges = users.findProfilesByIds(bySensor.values().stream().map(Judgment::getJudgedById).distinct().toList());
        var inspection = inspections.findInspectionState(analysisId,
                bySensor.values().stream().map(Judgment::getId).collect(Collectors.toSet()),
                sensors.stream().map(ReportSensor::equipmentId).collect(Collectors.toSet()));

        boolean adminMayRequest = role == User.Role.ADMIN && report.submitted();
        var items = sensors.stream()
                .map(sensor -> item(sensor, bySensor.get(sensor.sensorResultId()), judges, inspection, adminMayRequest))
                .toList();
        long reviewed = sensors.stream().filter(ReportSensor::reviewed).count();
        long pending = analyzableIds.size() - bySensor.size();
        boolean canSubmit = role == User.Role.USER && !report.submitted()
                && !sensors.isEmpty() && reviewed == sensors.size() && pending == 0;
        return new JudgmentListResponse(analysisId,
                report.submitted() ? SubmissionStatus.SUBMITTED : SubmissionStatus.DRAFT,
                sensors.size(), reviewed, pending, canSubmit, items);
    }

    private static JudgmentListResponse.Item item(ReportSensor sensor, Judgment judgment,
                                                  Map<Long, UserService.UserProfile> judges, InspectionState inspection,
                                                  boolean adminMayRequest) {
        Long judgmentId = judgment == null ? null : judgment.getId();
        boolean requested = judgmentId != null && inspection.requestedJudgmentIds().contains(judgmentId);
        boolean canRequest = adminMayRequest && judgmentId != null && !requested
                && !inspection.lockedEquipmentIds().contains(sensor.equipmentId());
        var judge = judgment == null ? null
                : Objects.requireNonNull(judges.get(judgment.getJudgedById()), "Missing judgment author");
        return new JudgmentListResponse.Item(sensor.equipmentId(), sensor.equipmentCode(), sensor.sensor(), "ANALOG",
                displayOrder(sensor.sensor()), sensor.aiStatus(),
                sensor.aiStatus() == AiStatus.UNANALYZED ? sensor.unanalyzedReason() : null,
                judgmentId, judgment == null ? null : judgment.getJudgment(),
                judgment == null ? null : JudgmentService.compare(sensor.aiStatus(), judgment.getJudgment()),
                sensor.reviewed(), judge == null ? null : new Judge(judge.id(), judge.name(), judge.role().name()),
                judgment == null ? null : judgment.getJudgedAt().toInstant(ZoneOffset.UTC), requested, canRequest,
                sensor.explanationStatus() == ExplanationStatus.SUCCESS ? sensor.aiExplanation() : null,
                sensor.explanationStatus());
    }

    private static int displayOrder(String sensor) {
        int position = SENSOR_ORDER.indexOf(sensor);
        if (position < 0) {
            throw new IllegalStateException("Unexpected sensor key in judgment report");
        }
        return position + 1;
    }

    private static BusinessException unavailable() {
        return new BusinessException(JudgmentErrorCode.ANALYSIS_UNAVAILABLE);
    }
}
