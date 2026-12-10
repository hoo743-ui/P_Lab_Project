package com.plab.backend.judgment.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record SaveJudgmentRequest(
        @NotBlank @Pattern(regexp = "ACTUAL_ANOMALY|NORMAL") String judgment
) {
    @JsonAnySetter
    public void rejectUnknownField(String name, JsonNode value) {
        throw new IllegalArgumentException("정의되지 않은 판정 요청 필드입니다");
    }
}
