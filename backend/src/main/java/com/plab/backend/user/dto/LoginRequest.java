package com.plab.backend.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank String password,
        @NotBlank @Pattern(regexp = "USER|ADMIN") String expectedRole
) {
    @Override
    public String toString() {
        return "LoginRequest[password=<redacted>]";
    }
}
