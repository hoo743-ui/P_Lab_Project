package com.plab.backend.user.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank String password,
        @NotBlank @Pattern(regexp = "USER|ADMIN") String expectedRole
) {
    @JsonAnySetter
    public void rejectUnknownField(String name, JsonNode value) {
        throw new IllegalArgumentException("정의되지 않은 로그인 요청 필드입니다");
    }

    @Override
    public String toString() {
        return "LoginRequest[password=<redacted>]";
    }
}
