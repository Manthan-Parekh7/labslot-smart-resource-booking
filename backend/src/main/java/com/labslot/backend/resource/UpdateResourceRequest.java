package com.labslot.backend.resource;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload for updating resource metadata without modifying status.
 */
public record UpdateResourceRequest(
        @NotBlank(message = "Resource name must not be blank")
        @Size(max = 150, message = "Resource name must not exceed 150 characters")
        String name,
        @NotNull(message = "Resource category is required")
        ResourceCategory category,
        String description
) {
}
