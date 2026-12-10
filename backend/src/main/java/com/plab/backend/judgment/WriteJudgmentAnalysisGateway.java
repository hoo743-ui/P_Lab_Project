package com.plab.backend.judgment;

import com.plab.backend.analysis.AnalysisJudgmentService;
import com.plab.backend.analysis.AnalysisQueryService;
import com.plab.backend.upload.AnalysisSession;
import com.plab.backend.upload.AnalysisSessionLockService;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "plab.judgment.analysis-integration-enabled", havingValue = "true")
@Transactional(propagation = Propagation.MANDATORY)
public class WriteJudgmentAnalysisGateway implements JudgmentAnalysisGateway {

    private final AnalysisSessionLockService sessions;
    private final AnalysisJudgmentService analysis;
    private final AnalysisQueryService queries;

    @Override
    public Optional<AnalysisState> findForUpdate(long analysisId, long equipmentId, String sensorKey) {
        return sessions.lock(analysisId).flatMap(session -> analysis.findTarget(analysisId, equipmentId, sensorKey)
                .map(target -> new AnalysisState(reportOpen(session), isSubmitted(session),
                        target.equipmentReviewLocked(), target.sensor().map(sensor ->
                        new SensorResult(sensor.id(), sensor.key(), parseAiStatus(sensor.aiStatus()), sensor.reviewed())))));
    }

    @Override
    public void clearReview(long sensorResultId) {
        analysis.clearReview(sensorResultId);
    }

    @Override
    public LocalDateTime markReviewedIfNeeded(long sensorResultId, long reviewerId, LocalDateTime reviewedAt) {
        return analysis.review(sensorResultId, reviewerId, reviewedAt);
    }

    @Override
    public ReviewProgress getReviewProgress(long analysisId) {
        var sensors = analysis.completedSensors(analysisId);
        long reviewed = sensors.stream().filter(AnalysisJudgmentService.Sensor::reviewed).count();
        var required = sensors.stream()
                .filter(sensor -> parseAiStatus(sensor.aiStatus()) != AiStatus.UNANALYZED)
                .map(AnalysisJudgmentService.Sensor::id)
                .collect(Collectors.toUnmodifiableSet());
        return new ReviewProgress(reviewed, sensors.size(), required);
    }

    @Override
    public Optional<SubmissionState> findSubmissionForUpdate(long analysisId) {
        return sessions.lock(analysisId).map(session -> new SubmissionState(reportOpen(session),
                isSubmitted(session) ? Optional.of(submission(session)) : Optional.empty()));
    }

    @Override
    public SubmittedAnalysis submit(long analysisId, long submittedBy, LocalDateTime submittedAt) {
        var session = sessions.lock(analysisId).orElseThrow();
        session.submit(submittedBy, submittedAt);
        return submission(session);
    }

    @Override
    public Optional<JudgmentReport> findJudgmentReport(long analysisId) {
        var report = queries.findJudgmentReport(analysisId);
        var sensors = report.equipments().stream()
                .flatMap(equipment -> equipment.sensors().stream().map(sensor -> new ReportSensor(
                        sensor.sensorResultId(), equipment.equipmentId(), equipment.equipmentCode(),
                        sensor.sensorKey(), parseAiStatus(sensor.aiStatus()), sensor.aiFailureReason(),
                        sensor.reviewed(), false, sensor.aiExplanation(),
                        ExplanationStatus.valueOf(sensor.explanationStatus()))))
                .toList();
        return Optional.of(new JudgmentReport(report.reportAvailable(), report.submitted(), sensors));
    }

    private static AiStatus parseAiStatus(String status) {
        try {
            return AiStatus.valueOf(status.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Unsupported stored AI sensor status", exception);
        }
    }

    private static boolean isSubmitted(AnalysisSession session) {
        return session.getStatus() == AnalysisSession.Status.SUBMITTED;
    }

    private static boolean reportOpen(AnalysisSession session) {
        return session.getStatus() == AnalysisSession.Status.JUDGING || isSubmitted(session);
    }

    private static SubmittedAnalysis submission(AnalysisSession session) {
        return new SubmittedAnalysis(session.getSubmittedBy(), session.getSubmittedAt());
    }
}