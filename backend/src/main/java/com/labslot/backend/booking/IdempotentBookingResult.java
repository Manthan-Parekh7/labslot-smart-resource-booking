package com.labslot.backend.booking;

import java.util.Objects;
import tools.jackson.databind.JsonNode;

/**
 * Result of an idempotent booking request, containing the HTTP-style status code,
 * the JSON response snapshot, and whether the response was replayed from storage.
 */
public record IdempotentBookingResult(
        int statusCode,
        JsonNode responseBody,
        boolean replayed
) {
    public IdempotentBookingResult {
        Objects.requireNonNull(responseBody, "responseBody must not be null");
    }
}
