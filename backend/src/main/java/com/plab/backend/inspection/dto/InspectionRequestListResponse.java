package com.plab.backend.inspection.dto;

import com.plab.backend.inspection.InspectionRequest;
import java.time.Instant;
import java.util.List;

public record InspectionRequestListResponse(
        List<Item> items, int page, int size, long totalElements, boolean hasNext
) {
    public record Item(long requestId, InspectionRequest.Status status, String memo, String requestedByName,
                       List<String> equipmentCodes, int totalItemCount, long checkedItemCount, Instant createdAt,
                       List<String> sensors) {
    }
}
