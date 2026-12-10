package com.labslot.backend.booking;

/**
 * Thrown when a booking request overlaps with an existing confirmed booking.
 */
public class BookingConflictException extends RuntimeException {

    public BookingConflictException(String message) {
        super(message);
    }
}
