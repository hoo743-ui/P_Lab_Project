
package com.plab.backend.analysis;

import com.plab.backend.global.client.AiPredictResult;
import com.plab.backend.upload.AnalysisSessionRepository;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AnalysisResultService {

    private final AnalysisSessionRepository sessionRepository;
    private final AnalysisResultRepository analysisResultRepository;
    private final SensorResultRepository sensorResultRepository;
    private final AnomalyScoreRepository anomalyScoreRepository;
    private final AnomalyIntervalRepository anomalyIntervalRepository;

    // AI 분석 결과 전체 저장
    @Transactional
    public void saveResult(
        Long sessionId,
        Long resultId,
        AiPredictResult response
    ) {
        sessionRepository.findByIdForUpdate(sessionId)
            .orElseThrow(() ->
                new IllegalStateException("분석 세션이 없습니다.")
            );

        AnalysisResult result =
            analysisResultRepository.findById(resultId)
                .orElseThrow(() ->
                    new IllegalStateException("분석 결과가 없습니다.")
                );

        if (!sessionId.equals(result.getSessionId())) {
            throw new IllegalStateException(
                "분석 세션과 결과가 일치하지 않습니다."
            );
        }

        if (!"PROCESSING".equals(result.getStatus())) {
            throw new IllegalStateException(
                "분석 진행 중인 결과만 저장할 수 있습니다."
            );
        }

        if (sensorResultRepository.countByResultId(resultId) > 0
            || anomalyScoreRepository.existsByResultId(resultId)
            || anomalyIntervalRepository.existsByResultId(resultId)) {
            throw new IllegalStateException(
                "이미 저장된 상세 분석 결과가 있습니다."
            );
        }

        result.completeAnalysis(response);

        saveSensorResults(resultId, response.sensorResults());
        saveAnomalyScores(resultId, response.scores());
        saveAnomalyIntervals(resultId, response.events());
    }

    // 센서별 AI 분석 결과 저장
    private void saveSensorResults(
        Long resultId,
        List<AiPredictResult.SensorResult> sensors
    ) {
        if (sensors == null || sensors.isEmpty()) {
            return;
        }

        List<SensorResult> entities = new ArrayList<>();

        for (AiPredictResult.SensorResult sensor : sensors) {
            entities.add(
                SensorResult.create(
                    resultId,
                    sensor.sensor(),
                    sensor.status(),
                    sensor.alarmMinutes(),
                    sensor.failureReason()
                )
            );
        }

        sensorResultRepository.saveAll(entities);
    }

    // 이상 점수 시계열 저장
    private void saveAnomalyScores(
        Long resultId,
        AiPredictResult.Scores scores
    ) {
        if (scores == null) {
            return;
        }

        if (scores.timestamps() == null
            || scores.values() == null
            || scores.timestamps().size()
            != scores.values().size()) {

            throw new IllegalArgumentException(
                "이상 점수와 시각 데이터가 일치하지 않습니다."
            );
        }

        List<AnomalyScore> entities = new ArrayList<>();

        for (int i = 0; i < scores.timestamps().size(); i++) {

            entities.add(
                AnomalyScore.create(
                    resultId,
                    toUtcDateTime(scores.timestamps().get(i)),
                    scores.values().get(i)
                )
            );
        }

        anomalyScoreRepository.saveAll(entities);
    }

    // 이상 발생 구간 저장
    private void saveAnomalyIntervals(
        Long resultId,
        List<AiPredictResult.Event> events
    ) {
        if (events == null || events.isEmpty()) {
            return;
        }

        List<AnomalyInterval> entities = new ArrayList<>();

        for (AiPredictResult.Event event : events) {

            entities.add(
                AnomalyInterval.create(
                    resultId,
                    toUtcDateTime(event.start()),
                    toUtcDateTime(event.end()),
                    event.alarmMinutes(),
                    event.peakScore(),
                    event.level(),
                    convertEventSensors(event.sensors()),
                    convertTopSensors(event.topSensors())
                )
            );
        }

        anomalyIntervalRepository.saveAll(entities);
    }

    // 이상 구간 센서 JSON 변환
    private List<Map<String, Object>> convertEventSensors(
        List<AiPredictResult.EventSensor> sensors
    ) {
        List<Map<String, Object>> result = new ArrayList<>();

        if (sensors == null) {
            return result;
        }

        for (AiPredictResult.EventSensor sensor : sensors) {
            Map<String, Object> item = new LinkedHashMap<>();

            item.put("sensor", sensor.sensor());
            item.put("alarm_minutes", sensor.alarmMinutes());

            result.add(item);
        }

        return result;
    }

    // 주요 기여 센서 JSON 변환
    private List<Map<String, Object>> convertTopSensors(
        List<AiPredictResult.TopSensor> sensors
    ) {
        List<Map<String, Object>> result = new ArrayList<>();

        if (sensors == null) {
            return result;
        }

        for (AiPredictResult.TopSensor sensor : sensors) {
            Map<String, Object> item = new LinkedHashMap<>();

            item.put("sensor", sensor.sensor());
            item.put("share_pct", sensor.sharePct());

            result.add(item);
        }

        return result;
    }

    // FastAPI UTC 시각을 DB 저장 형식으로 변환
    private LocalDateTime toUtcDateTime(String timestamp) {
        return OffsetDateTime.parse(timestamp)
            .withOffsetSameInstant(ZoneOffset.UTC)
            .toLocalDateTime();
    }
}
