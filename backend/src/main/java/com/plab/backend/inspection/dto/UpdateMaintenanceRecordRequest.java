package com.plab.backend.inspection.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record UpdateMaintenanceRecordRequest(
        LocalDate maintenanceDate,
        @Size(min = 1, max = 100) String partName,
        @Size(min = 1, max = 2000) String actionDescription
) {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static UpdateMaintenanceRecordRequest fromJson(JsonNode body) {
        if (!body.isObject()) {
            throw new IllegalArgumentException("JSON 객체를 입력해 주세요");
        }
        var fields = body.fieldNames();
        while (fields.hasNext()) {
            switch (fields.next()) {
                case "maintenance_date", "part_name", "action_description" -> {}
                default -> throw new IllegalArgumentException("수정할 수 없는 필드입니다");
            }
        }
        String date = readText(body.get("maintenance_date"));
        String part = readText(body.get("part_name"));
        String action = readText(body.get("action_description"));
        if (date == null && part == null && action == null) {
            throw new IllegalArgumentException("수정할 필드를 하나 이상 입력해 주세요");
        }
        return new UpdateMaintenanceRecordRequest(parseDate(date), part == null ? null : part.strip(),
                action == null ? null : action.strip());
    }

    private static LocalDate parseDate(String date) {
        if (date == null) {
            return null;
        }
        if (!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new IllegalArgumentException("정비 날짜는 YYYY-MM-DD 형식이어야 합니다");
        }
        LocalDate parsed = LocalDate.parse(date);
        if (parsed.getYear() < 1000) {
            throw new IllegalArgumentException("정비 날짜가 저장 가능한 범위를 벗어났습니다");
        }
        return parsed;
    }

    private static String readText(JsonNode value) {
        if (value == null) {
            return null;
        }
        if (!value.isTextual()) {
            throw new IllegalArgumentException("문자열을 입력해 주세요");
        }
        return value.textValue();
    }
}
