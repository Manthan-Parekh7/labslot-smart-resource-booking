package com.labslot.backend.user;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for changing a user's role.
 */
public record ChangeUserRoleRequest(
        @NotNull(message = "Role is required")
        UserRole role
) {
}
