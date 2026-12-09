package com.plab.backend.inspection.dto;

import com.plab.backend.inspection.MaintenanceRecord;
import java.time.Instant;

public record CreateMaintenanceRecordResponse(
        long recordId, long requestId, long inspectionItemId, long equipmentId, MaintenanceRecord.Status status,
        int version, Instant createdAt, String sensor
) {
}
