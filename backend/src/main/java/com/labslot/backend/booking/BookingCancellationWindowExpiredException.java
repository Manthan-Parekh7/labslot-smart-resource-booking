package com.labslot.backend.booking;

import java.time.Instant;

/**
 * Thrown when attempting to cancel a booking at or after its scheduled start time.
 */
public class BookingCancellationWindowExpiredException extends RuntimeException {

    public BookingCancellationWindowExpiredException(Long bookingId, Instant startTime) {
        super("Booking " + bookingId + " cannot be cancelled at or after start time " + startTime);
    }
}
