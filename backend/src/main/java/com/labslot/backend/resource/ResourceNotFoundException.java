package com.labslot.backend.resource;

/**
 * Thrown when a requested {@link Resource} does not exist.
 */
public class ResourceNotFoundException extends RuntimeException {

    private final Long resourceId;

    public ResourceNotFoundException(Long resourceId) {
        super("Resource not found with id: " + resourceId);
        this.resourceId = resourceId;
    }

    public Long getResourceId() {
        return resourceId;
    }
}
