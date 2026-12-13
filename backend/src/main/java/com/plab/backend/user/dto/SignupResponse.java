package com.plab.backend.user.dto;

import com.plab.backend.user.User;
import java.time.Instant;
import java.time.ZoneOffset;

public record SignupResponse(RegisteredUser user) {

    public static SignupResponse from(User user) {
        return new SignupResponse(new RegisteredUser(
                user.getId(),
                user.getEmail(),
                user.getName(),
                user.getRole(),
                user.getCreatedAt().toInstant(ZoneOffset.UTC)));
    }

    public record RegisteredUser(Long id, String email, String name, User.Role role, Instant createdAt) {
    }
}
