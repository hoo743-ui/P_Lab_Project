package com.plab.backend.user.dto;

import com.plab.backend.user.User;
import java.time.Instant;
import java.time.ZoneOffset;

public record LoginResponse(AuthenticatedUser user) {

    public static LoginResponse from(User user) {
        return new LoginResponse(new AuthenticatedUser(
                user.getId(),
                user.getEmail(),
                user.getName(),
                user.getRole(),
                user.getCreatedAt().toInstant(ZoneOffset.UTC)));
    }

    public record AuthenticatedUser(Long id, String email, String name, User.Role role, Instant createdAt) {
    }
}
