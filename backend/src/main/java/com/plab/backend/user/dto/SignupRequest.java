package com.plab.backend.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank String password,
        @NotBlank @Size(max = 50) String name
) {
    public SignupRequest {
        if (name != null) {
            name = name.strip();
        }
    }

    @Override
    public String toString() {
        return "SignupRequest[password=<redacted>]";
    }
}
