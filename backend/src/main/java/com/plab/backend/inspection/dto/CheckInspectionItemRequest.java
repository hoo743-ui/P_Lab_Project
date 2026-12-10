package com.plab.backend.inspection.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record CheckInspectionItemRequest(
        @NotNull @Schema(type = "boolean") JsonNode checked
) {
    public CheckInspectionItemRequest {
        if (checked != null && !checked.isBoolean()) {
            throw new IllegalArgumentException("checked는 Boolean이어야 합니다");
        }
    }
}
