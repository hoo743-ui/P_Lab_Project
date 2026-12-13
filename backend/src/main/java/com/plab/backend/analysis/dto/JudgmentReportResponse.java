package com.plab.backend.analysis.dto;

import java.util.List;

public record JudgmentReportResponse(
    Long analysisId,
    boolean reportAvailable,
    boolean submitted,
    List<EquipmentResult> equipments
) {

    public record EquipmentResult(
        Long equipmentId,
        String equipmentCode,
        List<SensorResult> sensors
    ) {
    }

    public record SensorResult(
        Long sensorResultId,
        String sensorKey,
        String aiStatus,
        String aiFailureReason,
        boolean reviewed,
        String aiExplanation,
        String explanationStatus
    ) {
    }
}
