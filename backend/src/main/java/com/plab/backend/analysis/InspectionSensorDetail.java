package com.plab.backend.analysis;

import java.math.BigDecimal;

public record InspectionSensorDetail(
    Long sensorResultId,
    Long analysisId,
    Long equipmentId,
    String sensorKey,
    BigDecimal healthIndex,
    String riskLevel,
    String dataStatus
) {
}