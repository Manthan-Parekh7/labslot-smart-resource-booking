package com.labslot.backend.booking;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

/**
 * Public request payload for creating a booking. Intentionally omits {@code userId},
 * booking status, and generated fields.
 */
public record CreateBookingRequest(
        @NotNull(message = "resourceId is required")
        @Positive(message = "resourceId must be positive")
        Long resourceId,

        @NotNull(message = "startTime is required")
        Instant startTime,

        @NotNull(message = "endTime is required")
        Instant endTime
) {
}
