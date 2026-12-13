package com.labslot.backend.resource;

import java.time.Instant;

/**
 * Public API representation of a {@link Resource}.
 */
public record ResourceResponse(
        Long id,
        String name,
        ResourceCategory category,
        String description,
        ResourceStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static ResourceResponse from(Resource resource) {
        return new ResourceResponse(
                resource.getId(),
                resource.getName(),
                resource.getCategory(),
                resource.getDescription(),
                resource.getStatus(),
                resource.getCreatedAt(),
                resource.getUpdatedAt()
        );
    }
}
