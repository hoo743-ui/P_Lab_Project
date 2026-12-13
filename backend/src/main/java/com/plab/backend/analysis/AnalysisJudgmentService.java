
package com.plab.backend.analysis;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class AnalysisJudgmentService {

    private final AnalysisResultRepository results;
    private final SensorResultRepository sensors;

    public Optional<Target> findTarget(long sessionId, long equipmentId, String sensorKey) {
        return results.findBySessionIdAndEquipmentId(sessionId, equipmentId).filter(result -> "COMPLETED".equals(result.getStatus())).map(result -> {
            var rows = sensors.findAllByResultIdOrderByIdAsc(result.getId());
            boolean locked = rows.size() == 7 && rows.stream().allMatch(SensorResult::isReviewed);
            var sensor = rows.stream().filter(row -> row.getSensorName().equals(sensorKey))
                .findFirst().map(row -> new Sensor(row.getId(), row.getSensorName(),
                    row.getAiStatus(), row.isReviewed()));
            return new Target(locked, sensor);
        });
    }

    public void clearReview(long sensorId) {
        sensors.findById(sensorId).orElseThrow().resetReview();
    }

    public LocalDateTime review(long sensorId, long reviewerId, LocalDateTime reviewedAt) {
        var sensor = sensors.findById(sensorId).orElseThrow();
        if (!sensor.isReviewed()) {
            sensor.completeReview(reviewerId, reviewedAt);
        }
        return sensor.getReviewedAt();
    }

    public List<Sensor> completedSensors(long sessionId) {
        return results.findAllBySessionIdAndStatus(sessionId, "COMPLETED").stream()
            .flatMap(result -> sensors.findAllByResultIdOrderByIdAsc(result.getId()).stream())
            .map(row -> new Sensor(row.getId(), row.getSensorName(), row.getAiStatus(), row.isReviewed()))
            .toList();
    }

    public record Target(boolean equipmentReviewLocked, Optional<Sensor> sensor) {
    }

    public record Sensor(long id, String key, String aiStatus, boolean reviewed) {
    }
}
