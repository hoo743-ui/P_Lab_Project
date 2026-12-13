package com.plab.backend.inspection.dto;

import com.plab.backend.inspection.MaintenanceRecord;
import java.time.Instant;

public record MaintenanceRecordConfirmationResponse(
        long recordId, MaintenanceRecord.Status status, ConfirmedBy confirmedBy, Instant confirmedAt, int version
) {
    public record ConfirmedBy(long id, String name) {
    }
}
