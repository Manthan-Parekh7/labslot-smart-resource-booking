package com.labslot.backend.booking;

/**
 * Thrown when an idempotency key is reused with a different request payload.
 */
public class IdempotencyKeyMismatchException extends RuntimeException {

    public IdempotencyKeyMismatchException(String idempotencyKey) {
        super("Idempotency key '" + idempotencyKey + "' was already used with a different request payload");
    }
}
