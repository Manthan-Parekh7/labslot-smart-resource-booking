package com.labslot.backend.auth;

import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRole;
import java.time.Instant;

/**
 * Safe public user representation returned by auth endpoints (never includes passwordHash).
 */
public record AuthUserResponse(
        Long id,
        String name,
        String email,
        UserRole role,
        Instant createdAt
) {
    public static AuthUserResponse from(User user) {
        return new AuthUserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getCreatedAt()
        );
    }
}
