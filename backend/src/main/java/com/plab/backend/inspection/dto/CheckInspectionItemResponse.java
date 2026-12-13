package com.plab.backend.inspection.dto;

import com.plab.backend.inspection.InspectionRequest;
import java.time.Instant;

public record CheckInspectionItemResponse(
        long requestId, long itemId, boolean checked, Instant checkedAt, CheckedBy checkedBy,
        InspectionRequest.Status status, long checkedItemCount, long totalItemCount,
        boolean canWriteMaintenance, String sensor
) {
    public record CheckedBy(long id, String name) {
    }
}
