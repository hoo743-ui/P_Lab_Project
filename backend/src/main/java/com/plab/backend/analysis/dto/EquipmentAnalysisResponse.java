
package com.plab.backend.analysis.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record EquipmentAnalysisResponse(

    Long analysisId,
    Long resultId,
    Long equipmentId,

    String equipmentCode,
    String equipmentName,
    LocalDate dataDate,

    String status,
    String aiStatus,
    String dataStatus,
    String riskLevel,

    BigDecimal healthIndex,
    Double alarmHours,
    Double judgedHours,
    Double frozenHours,
    Double alarmRatio,
    Double peakScore,
    Double alarmThreshold,

    Integer warningMinutes,
    Integer dangerMinutes,

    String bundleVersion,
    String unanalyzedReason,

    String aiExplanation,
    String explanationStatus,

    boolean submitted,
    boolean reviewed,

    List<HealthTrend> healthTrend,
    List<SensorDetail> sensorResults,
    List<IntervalDetail> intervals

) {

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record HealthTrend(

        LocalDate dataDate,
        BigDecimal healthIndex,
        String riskLevel

    ) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record SensorDetail(

        Long sensorResultId,
        String sensorName,
        String aiStatus,
        Double aiAlarmMinutes,
        String aiFailureReason,

        boolean reviewed,
        Long reviewedBy,
        LocalDateTime reviewedAt,

        String aiExplanation,
        String explanationStatus

    ) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record IntervalDetail(

        Long intervalId,
        LocalDateTime startTime,
        LocalDateTime endTime,

        Double alarmMinutes,
        Double maxScore,
        String riskLevel,

        List<Map<String, Object>> sensors,
        List<Map<String, Object>> topSensors,

        String description

    ) {
    }
}
