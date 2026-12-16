package com.labslot.backend.user;

import java.time.Instant;

/**
 * Safe public/admin representation of a {@link User} (never includes {@code passwordHash}).
 */
public record UserResponse(
        Long id,
        String name,
        String email,
        UserRole role,
        boolean enabled,
        Instant createdAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.isEnabled(),
                user.getCreatedAt()
        );
    }
}
