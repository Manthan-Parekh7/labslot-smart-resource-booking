package com.labslot.backend.booking;

import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Orchestrates idempotent booking creation by combining atomic PostgreSQL key claiming,
 * deterministic request fingerprinting, concurrency-safe booking creation, and response
 * snapshot persistence within a single database transaction.
 */
@Service
public class IdempotentBookingService {

    private static final int CREATED_STATUS = 201;
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

    private final BookingService bookingService;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final ObjectMapper objectMapper;

    public IdempotentBookingService(
            BookingService bookingService,
            IdempotencyRecordRepository idempotencyRecordRepository,
            ObjectMapper objectMapper
    ) {
        this.bookingService = bookingService;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public IdempotentBookingResult createBooking(
            Long userId,
            String idempotencyKey,
            Long resourceId,
            Instant startTime,
            Instant endTime
    ) {
        validateRequestIdentifiers(userId, idempotencyKey);
        String requestHash = BookingRequestFingerprint.generate(resourceId, startTime, endTime);

        int claimed = idempotencyRecordRepository.claimKey(userId, idempotencyKey, requestHash);
        if (claimed == 1) {
            Booking booking = bookingService.createBooking(userId, resourceId, startTime, endTime);
            IdempotencyRecord record = idempotencyRecordRepository
                    .findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException(
                            "Claimed idempotency record not found for key: " + idempotencyKey
                    ));

            JsonNode responseSnapshot = buildBookingResponseSnapshot(booking);
            record.completeResponse(CREATED_STATUS, responseSnapshot);
            return new IdempotentBookingResult(CREATED_STATUS, responseSnapshot, false);
        }

        return replayExistingResponse(userId, idempotencyKey, requestHash);
    }

    private IdempotentBookingResult replayExistingResponse(
            Long userId,
            String idempotencyKey,
            String requestHash
    ) {
        IdempotencyRecord existing = idempotencyRecordRepository
                .findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .orElseThrow(() -> new IllegalStateException(
                        "Idempotency key claim returned 0, but no record exists for key: " + idempotencyKey
                ));

        if (!existing.getRequestHash().equals(requestHash)) {
            throw new IdempotencyKeyMismatchException(idempotencyKey);
        }

        if (existing.getResponseStatus() == null || existing.getResponseBody() == null) {
            throw new IllegalStateException(
                    "Incomplete idempotency record found for key: " + idempotencyKey
            );
        }

        return new IdempotentBookingResult(
                existing.getResponseStatus(),
                existing.getResponseBody(),
                true
        );
    }

    private JsonNode buildBookingResponseSnapshot(Booking booking) {
        return objectMapper.createObjectNode()
                .put("bookingId", booking.getId())
                .put("resourceId", booking.getResource().getId())
                .put("startTime", booking.getStartTime().toString())
                .put("endTime", booking.getEndTime().toString())
                .put("status", booking.getStatus().name());
    }

    private void validateRequestIdentifiers(Long userId, String idempotencyKey) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey must not be null or blank");
        }
        if (idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "idempotencyKey must not exceed " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters"
            );
        }
    }
}
