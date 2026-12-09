package com.labslot.backend.resource;

/**
 * Operational statuses for a resource, matching the {@code chk_resource_status} constraint.
 */
public enum ResourceStatus {
    ACTIVE,
    MAINTENANCE,
    INACTIVE
}
