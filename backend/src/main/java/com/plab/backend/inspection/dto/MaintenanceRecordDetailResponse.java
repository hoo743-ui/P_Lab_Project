package com.plab.backend.inspection.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plab.backend.inspection.MaintenanceRecord;
import java.time.Instant;
import java.time.LocalDate;

public record MaintenanceRecordDetailResponse(
        long recordId, long requestId, long inspectionItemId, long equipmentId, String equipmentCode,
        String equipmentName, LocalDate maintenanceDate, String partName, String actionDescription,
        MaintenanceRecord.Status status, Author author, Instant confirmedAt, @JsonProperty("is_edited") boolean edited,
        int version, Instant createdAt, Instant updatedAt, String sensor
) {
    public record Author(long id, String name) {
    }
}
