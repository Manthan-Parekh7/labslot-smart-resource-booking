package com.labslot.backend.resource;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for changing a resource's operational status.
 */
public record UpdateResourceStatusRequest(
        @NotNull(message = "Resource status is required")
        ResourceStatus status
) {
}
