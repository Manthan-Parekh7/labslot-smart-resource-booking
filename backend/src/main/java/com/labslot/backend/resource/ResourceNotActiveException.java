package com.labslot.backend.resource;

/**
 * Thrown when attempting to book a resource whose status is not {@link ResourceStatus#ACTIVE}.
 */
public class ResourceNotActiveException extends RuntimeException {

    public ResourceNotActiveException(Long resourceId, ResourceStatus status) {
        super("Resource " + resourceId + " is not active for booking (status: " + status + ")");
    }
}
