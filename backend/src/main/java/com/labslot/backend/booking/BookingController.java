package com.labslot.backend.booking;

import com.labslot.backend.auth.AuthenticatedUserIdResolver;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * REST endpoints for booking creation, retrieval, listing, and cancellation.
 */
@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";

    private final IdempotentBookingService idempotentBookingService;
    private final BookingService bookingService;

    public BookingController(
            IdempotentBookingService idempotentBookingService,
            BookingService bookingService
    ) {
        this.idempotentBookingService = idempotentBookingService;
        this.bookingService = bookingService;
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

    @GetMapping("/me")
    public ResponseEntity<BookingPageResponse> listMyBookings(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort
    ) {
        Long authenticatedUserId = AuthenticatedUserIdResolver.requireUserId(jwt);
        Sort parsedSort = parseSort(sort);
        return ResponseEntity.ok(bookingService.listBookingsForUser(authenticatedUserId, page, size, parsedSort));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<BookingPageResponse> listAllBookings(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort
    ) {
        Sort parsedSort = parseSort(sort);
        return ResponseEntity.ok(bookingService.listAllBookings(page, size, parsedSort));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingResponse> getBookingById(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication
    ) {
        Long authenticatedUserId = AuthenticatedUserIdResolver.requireUserId(jwt);
        return ResponseEntity.ok(bookingService.getBookingById(id, authenticatedUserId, isAdmin(authentication)));
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<BookingResponse> cancelBooking(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication
    ) {
        Long authenticatedUserId = AuthenticatedUserIdResolver.requireUserId(jwt);
        return ResponseEntity.ok(bookingService.cancelBooking(id, authenticatedUserId, isAdmin(authentication)));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> ADMIN_AUTHORITY.equals(authority.getAuthority()));
    }

    private Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.unsorted();
        }
        String[] parts = sortParam.split(",", -1);
        if (parts.length > 2 || parts[0].isBlank()) {
            throw new IllegalArgumentException("Invalid sort parameter format");
        }
        String field = parts[0].trim();
        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length == 2) {
            String dir = parts[1].trim();
            if ("asc".equalsIgnoreCase(dir)) {
                direction = Sort.Direction.ASC;
            } else if ("desc".equalsIgnoreCase(dir)) {
                direction = Sort.Direction.DESC;
            } else {
                throw new IllegalArgumentException("Invalid sort direction: " + dir);
            }
        }
        return Sort.by(direction, field);
    }
}
