package com.plab.backend.inspection.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.plab.backend.inspection.MaintenanceRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record MaintenanceRecordListResponse(List<Item> items, int page, int size, long totalElements, boolean hasNext) {

    public record Item(long recordId, long requestId, long inspectionItemId, long equipmentId, String equipmentCode,
                       String equipmentName, LocalDate maintenanceDate, String partName, String actionDescription,
                       String authorName, MaintenanceRecord.Status status, @JsonProperty("is_edited") boolean edited,
                       int version, String sensor, Instant createdAt) {
    }
}
