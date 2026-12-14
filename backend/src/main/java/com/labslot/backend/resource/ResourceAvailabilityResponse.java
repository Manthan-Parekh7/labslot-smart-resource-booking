package com.labslot.backend.resource;

import java.time.Instant;

/**
 * Read-only availability response for a {@link Resource} over a requested UTC interval.
 */
public record ResourceAvailabilityResponse(
        Long resourceId,
        Instant startTime,
        Instant endTime,
        boolean available,
        ResourceAvailabilityReason reason
) {
    public static ResourceAvailabilityResponse available(
            Long resourceId,
            Instant startTime,
            Instant endTime
    ) {
        return new ResourceAvailabilityResponse(resourceId, startTime, endTime, true, null);
    }

    public static ResourceAvailabilityResponse unavailable(
            Long resourceId,
            Instant startTime,
            Instant endTime,
            ResourceAvailabilityReason reason
    ) {
        return new ResourceAvailabilityResponse(resourceId, startTime, endTime, false, reason);
    }
}
