package com.labslot.backend.common;

import java.time.Instant;
import java.util.Map;

/**
 * Standard JSON error payload returned by the REST API and security error handlers.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors
) {
    public ApiErrorResponse(int status, String error, String message, String path) {
        this(Instant.now(), status, error, message, path, null);
    }

    public ApiErrorResponse(
            int status,
            String error,
            String message,
            String path,
            Map<String, String> fieldErrors
    ) {
        this(Instant.now(), status, error, message, path, fieldErrors);
    }
}
