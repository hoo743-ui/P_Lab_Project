package com.plab.backend.global.client;

import java.util.List;

/**
 * POST /internal/predict 응답의 data 부분. 필드 이름은 snake_case로 자동 변환된다 (nPoints ↔ n_points).
 * 분석 불가(UNANALYZED)일 때는 healthIndex, alarmHours, peakScore, scores 가 null 이다.
 */
public record AiPredictResult(
        String bundleVersion,
        String start,
        String end,
        Integer nPoints,
        Double threshold,
        String status,
        String level,
        Double healthIndex,
        String dataStatus,
        String failureReason,
        Double judgedHours,
        Double alarmHours,
        Double frozenHours,
        Double alarmRatio,
        Double peakScore,
        List<Event> events,
        Scores scores) {

    public record Event(
            String start,
            String end,
            Double alarmMinutes,
            Double peakScore,
            String level,
            List<TopSensor> topSensors) {
    }

    public record TopSensor(String sensor, Double sharePct) {
    }

    public record Scores(Integer intervalSec, List<String> timestamps, List<Double> values) {
    }
}