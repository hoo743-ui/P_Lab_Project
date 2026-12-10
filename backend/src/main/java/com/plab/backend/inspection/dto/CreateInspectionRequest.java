package com.plab.backend.inspection.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;

public record CreateInspectionRequest(
        @NotNull @Positive Long analysisId,
        @NotEmpty List<@NotNull @Positive Long> judgmentIds,
        @Size(max = 1000) String memo
) {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static CreateInspectionRequest fromJson(JsonNode body) {
        if (!body.isObject()) {
            throw new IllegalArgumentException("JSON 객체를 입력해 주세요");
        }
        JsonNode ids = body.get("judgment_ids");
        List<Long> parsedIds = null;
        if (ids != null && !ids.isNull()) {
            if (!ids.isArray()) {
                throw new IllegalArgumentException("judgment_ids는 배열이어야 합니다");
            }
            parsedIds = new ArrayList<>(ids.size());
            for (JsonNode value : ids) {
                parsedIds.add(readId(value));
            }
        }
        JsonNode memo = body.get("memo");
        if (memo != null && !memo.isNull() && !memo.isTextual()) {
            throw new IllegalArgumentException("memo는 문자열이어야 합니다");
        }
        return new CreateInspectionRequest(readId(body.get("analysis_id")), parsedIds,
                memo == null ? null : memo.textValue());
    }

    private static Long readId(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isIntegralNumber() || !value.canConvertToLong()) {
            throw new IllegalArgumentException("ID는 정수여야 합니다");
        }
        return value.longValue();
    }
}
