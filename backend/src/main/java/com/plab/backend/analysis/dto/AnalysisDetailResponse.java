
package com.plab.backend.analysis.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AnalysisDetailResponse(

    Long analysisId,
    LocalDate dataDate,
    String status,

    String aiSummary,
    String summaryStatus,

    boolean submitted,
    Long submittedBy,
    LocalDateTime submittedAt,

    List<EquipmentResult> equipments

) {

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record EquipmentResult(

        Long resultId,
        Long equipmentId,
        String equipmentCode,
        String equipmentName,

        String status,
        String aiStatus,
        String dataStatus,

        BigDecimal healthIndex,
        String riskLevel,

        Double alarmHours,
        Double judgedHours,

        String aiExplanation,
        String explanationStatus,
        String unanalyzedReason,

        int totalSensorCount,
        int reviewedSensorCount,
        boolean reviewed

    ) {
    }
}
