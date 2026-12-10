
package com.plab.backend.analysis.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.time.LocalDateTime;
import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AnalysisStatusResponse(

    Long analysisId,
    String status,

    int totalCount,
    int completedCount,
    int failedCount,
    int progress,

    LocalDateTime queuedAt,
    LocalDateTime startedAt,
    LocalDateTime analyzedAt,

    String failureCode,
    String failureReason,

    List<EquipmentStatus> equipments

) {

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record EquipmentStatus(

        Long equipmentId,
        Long fileId,

        String status,
        String errorCode,
        String errorMessage,

        boolean canRetry

    ) {
    }
}
