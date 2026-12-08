package com.plab.backend.inspection.dto;

import com.plab.backend.inspection.InspectionRequest;
import java.time.Instant;
import java.util.List;

public record CreateInspectionResponse(
        long requestId, long analysisId, InspectionRequest.Status status, String memo, List<Item> items,
        Instant createdAt
) {
    public record Item(long itemId, long judgmentId, long equipmentId, boolean checked, String sensor) {
    }
}
