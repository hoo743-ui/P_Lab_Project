package com.plab.backend.inspection.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CreateMaintenanceRecordRequest(
        @NotNull @Positive Long inspectionItemId,
        @NotNull LocalDate maintenanceDate,
        @NotBlank @Size(max = 100) String partName,
        @NotBlank @Size(max = 2000) String actionDescription
) {
    public CreateMaintenanceRecordRequest {
        if (partName != null) {
            partName = partName.strip();
        }
        if (actionDescription != null) {
            actionDescription = actionDescription.strip();
        }
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static CreateMaintenanceRecordRequest fromJson(JsonNode body) {
        if (!body.isObject()) {
            throw new IllegalArgumentException("JSON 객체를 입력해 주세요");
        }
        JsonNode id = body.get("inspection_item_id");
        if (id != null && !id.isNull() && (!id.isIntegralNumber() || !id.canConvertToLong())) {
            throw new IllegalArgumentException("점검 항목 ID는 정수여야 합니다");
        }
        String date = readText(body.get("maintenance_date"));
        if (date != null && !date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new IllegalArgumentException("정비 날짜는 YYYY-MM-DD 형식이어야 합니다");
        }
        LocalDate maintenanceDate = date == null ? null : LocalDate.parse(date);
        if (maintenanceDate != null && maintenanceDate.getYear() < 1000) {
            throw new IllegalArgumentException("정비 날짜가 저장 가능한 범위를 벗어났습니다");
        }
        return new CreateMaintenanceRecordRequest(id == null || id.isNull() ? null : id.longValue(),
                maintenanceDate, readText(body.get("part_name")), readText(body.get("action_description")));
    }

    private static String readText(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isTextual()) {
            throw new IllegalArgumentException("문자열을 입력해 주세요");
        }
        return node.textValue();
    }
}
