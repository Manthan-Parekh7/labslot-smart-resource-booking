package com.labslot.backend.booking;

/**
 * Thrown when attempting to cancel a booking that is already cancelled.
 */
public class BookingAlreadyCancelledException extends RuntimeException {

    public BookingAlreadyCancelledException(Long bookingId) {
        super("Booking " + bookingId + " is already cancelled");
    }
}
