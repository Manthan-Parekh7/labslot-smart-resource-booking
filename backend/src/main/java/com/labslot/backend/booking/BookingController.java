package com.labslot.backend.booking;

import com.labslot.backend.auth.AuthenticatedUserIdResolver;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * REST endpoint for idempotent booking creation by authenticated users.
 */
@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final IdempotentBookingService idempotentBookingService;

    public BookingController(IdempotentBookingService idempotentBookingService) {
        this.idempotentBookingService = idempotentBookingService;
    }

    @PostMapping
    public ResponseEntity<JsonNode> createBooking(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @Valid @RequestBody CreateBookingRequest request
    ) {
        Long authenticatedUserId = AuthenticatedUserIdResolver.requireUserId(jwt);
        IdempotentBookingResult result = idempotentBookingService.createBooking(
                authenticatedUserId,
                idempotencyKey,
                request.resourceId(),
                request.startTime(),
                request.endTime()
        );
        return ResponseEntity.status(result.statusCode()).body(result.responseBody());
    }
}
