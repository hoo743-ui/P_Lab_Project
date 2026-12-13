
package com.plab.backend.analysis.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record SensorSeriesResponse(

    Long analysisId,
    Long equipmentId,
    String sensorName,

    String start,
    String end,

    Double alarmThreshold,

    Series sensorSeries,
    Series anomalySeries,

    List<Interval> intervals

) {

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Series(

        Integer intervalSec,
        List<String> timestamps,
        List<Double> values

    ) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Interval(

        String start,
        String end,
        String riskLevel

    ) {
    }
}
