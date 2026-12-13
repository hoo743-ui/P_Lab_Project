package com.plab.backend.inspection.dto;

import com.plab.backend.inspection.InspectionRequest;
import com.plab.backend.inspection.InspectionRequestLookup.Condition;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record InspectionRequestDetailResponse(
        long requestId, long analysisId, InspectionRequest.Status status, String memo, RequestedBy requestedBy,
        List<Item> items, long checkedItemCount, int totalItemCount, Instant createdAt, Instant closesAt
) {
    public record RequestedBy(long id, String name) {
    }

    public record Item(long itemId, long judgmentId, long equipmentId, String equipmentCode, String equipmentName,
                       BigDecimal healthScore, Condition condition, boolean checked, Instant checkedAt,
                       List<Long> maintenanceRecordIds, boolean canWriteMaintenance, String sensor) {
    }
}
