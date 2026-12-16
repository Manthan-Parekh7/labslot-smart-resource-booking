package com.labslot.backend.user;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for enabling or disabling a user account.
 */
public record UpdateUserStatusRequest(
        @NotNull(message = "Enabled status is required")
        Boolean enabled
) {
}
