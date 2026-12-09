
package com.plab.backend.global.client;

import java.util.List;

/**
 * POST /internal/predict 응답의 data 부분.
 * 2026-12-07 FastAPI 명세 기준.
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
    List<SensorResult> sensorResults,
    List<Event> events,
    Scores scores) {

    public record SensorResult(
        String sensor,
        String status,
        Double alarmMinutes,
        String failureReason) {
    }

    public record Event(
        String start,
        String end,
        Double alarmMinutes,
        Double peakScore,
        String level,
        List<EventSensor> sensors,
        List<TopSensor> topSensors) {
    }

    public record EventSensor(
        String sensor,
        Double alarmMinutes) {
    }

    public record TopSensor(
        String sensor,
        Double sharePct) {
    }

    public record Scores(
        Integer intervalSec,
        List<String> timestamps,
        List<Double> values) {
    }
}
