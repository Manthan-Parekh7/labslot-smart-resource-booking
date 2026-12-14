package com.labslot.backend.resource;

/**
 * Reason codes returned when a resource is unavailable for a requested interval.
 */
public enum ResourceAvailabilityReason {
    TIME_SLOT_UNAVAILABLE,
    RESOURCE_MAINTENANCE,
    RESOURCE_INACTIVE
}
