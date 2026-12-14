package com.labslot.backend.booking;

/**
 * Lifecycle statuses for a booking, matching the {@code chk_booking_status} constraint.
 */
public enum BookingStatus {
    PENDING,
    CONFIRMED,
    REJECTED,
    CANCELLED
}
