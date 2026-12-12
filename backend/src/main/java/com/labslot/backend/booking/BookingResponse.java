package com.labslot.backend.booking;

import java.time.Instant;

/**
 * Public read/cancel representation of a {@link Booking}.
 */
public record BookingResponse(
        Long bookingId,
        Long userId,
        Long resourceId,
        String resourceName,
        Instant startTime,
        Instant endTime,
        BookingStatus status,
        Instant createdAt,
        Instant cancelledAt
) {
    public static BookingResponse from(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getUser().getId(),
                booking.getResource().getId(),
                booking.getResource().getName(),
                booking.getStartTime(),
                booking.getEndTime(),
                booking.getStatus(),
                booking.getCreatedAt(),
                booking.getCancelledAt()
        );
    }
}
