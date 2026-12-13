package com.plab.backend.inspection.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plab.backend.inspection.MaintenanceRecord;
import java.time.Instant;

public record UpdateMaintenanceRecordResponse(
        long recordId, MaintenanceRecord.Status status, @JsonProperty("is_edited") boolean edited,
        int version, Instant updatedAt
) {
}
