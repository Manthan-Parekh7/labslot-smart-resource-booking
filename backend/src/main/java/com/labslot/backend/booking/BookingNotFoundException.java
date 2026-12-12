package com.labslot.backend.booking;

/**
 * Thrown when a requested {@link Booking} does not exist.
 */
public class BookingNotFoundException extends RuntimeException {

    public BookingNotFoundException(Long bookingId) {
        super("Booking not found with id: " + bookingId);
    }
}
