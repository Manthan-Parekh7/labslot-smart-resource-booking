package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.labslot.backend.resource.Resource;
import com.labslot.backend.resource.ResourceCategory;
import com.labslot.backend.resource.ResourceNotActiveException;
import com.labslot.backend.resource.ResourceRepository;
import com.labslot.backend.resource.ResourceStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRepository;
import com.labslot.backend.user.UserRole;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

@SpringBootTest
class IdempotentBookingServiceTest {

    private static final Instant START = Instant.parse("2026-12-25T10:00:00Z");
    private static final Instant END = Instant.parse("2026-12-25T11:00:00Z");

    @Autowired
    private IdempotentBookingService idempotentBookingService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ResourceRepository resourceRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    private final List<Long> createdUserIds = new ArrayList<>();
    private final List<Long> createdResourceIds = new ArrayList<>();
    private final List<TrackedIdempotencyKey> trackedIdempotencyKeys = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long resourceId : createdResourceIds) {
            List<Booking> bookings = bookingRepository.findByResourceId(resourceId);
            if (!bookings.isEmpty()) {
                bookingRepository.deleteAllInBatch(bookings);
            }
        }
        for (TrackedIdempotencyKey entry : trackedIdempotencyKeys) {
            idempotencyRecordRepository
                    .findByUserIdAndIdempotencyKey(entry.userId(), entry.idempotencyKey())
                    .ifPresent(idempotencyRecordRepository::delete);
        }
        trackedIdempotencyKeys.clear();
        if (!createdResourceIds.isEmpty()) {
            resourceRepository.deleteAllByIdInBatch(createdResourceIds);
            createdResourceIds.clear();
        }
        if (!createdUserIds.isEmpty()) {
            userRepository.deleteAllByIdInBatch(createdUserIds);
            createdUserIds.clear();
        }
    }

    @Test
    void createsBookingAndReplaysStoredResponseOnDuplicateKey() {
        User user = createTestUser("idem-svc-1@example.edu");
        Resource resource = createTestResource("Idempotent Lab 1", ResourceStatus.ACTIVE);
        String key = trackKey(user.getId(), "idem-key-1");

        IdempotentBookingResult first = idempotentBookingService.createBooking(
                user.getId(), key, resource.getId(), START, END
        );

        assertThat(first.statusCode()).isEqualTo(201);
        assertThat(first.replayed()).isFalse();
        assertThat(first.responseBody().get("bookingId").longValue()).isPositive();
        assertThat(first.responseBody().get("resourceId").longValue()).isEqualTo(resource.getId());
        assertThat(first.responseBody().get("startTime").stringValue()).isEqualTo(START.toString());
        assertThat(first.responseBody().get("endTime").stringValue()).isEqualTo(END.toString());
        assertThat(first.responseBody().get("status").stringValue()).isEqualTo("CONFIRMED");

        IdempotentBookingResult replay = idempotentBookingService.createBooking(
                user.getId(), key, resource.getId(), START, END
        );

        assertThat(replay.statusCode()).isEqualTo(201);
        assertThat(replay.replayed()).isTrue();
        assertBookingSnapshotEquals(replay.responseBody(), first.responseBody());

        List<Booking> bookings = bookingRepository.findByResourceId(resource.getId());
        assertThat(bookings).hasSize(1);

        IdempotencyRecord persistedRecord = idempotencyRecordRepository
                .findByUserIdAndIdempotencyKey(user.getId(), key)
                .orElseThrow();
        assertThat(persistedRecord.getResponseStatus()).isEqualTo(201);
        assertBookingSnapshotEquals(persistedRecord.getResponseBody(), first.responseBody());
    }

    @Test
    void rejectsKeyReuseWithDifferentResourceIdStartTimeOrEndTime() {
        User user = createTestUser("idem-svc-2@example.edu");
        Resource resource1 = createTestResource("Idempotent Lab 2A", ResourceStatus.ACTIVE);
        Resource resource2 = createTestResource("Idempotent Lab 2B", ResourceStatus.ACTIVE);
        String key = trackKey(user.getId(), "idem-key-mismatch");

        idempotentBookingService.createBooking(user.getId(), key, resource1.getId(), START, END);

        assertThatThrownBy(() -> idempotentBookingService.createBooking(
                user.getId(), key, resource2.getId(), START, END
        ))
                .isInstanceOf(IdempotencyKeyMismatchException.class)
                .hasMessageContaining(key);

        assertThatThrownBy(() -> idempotentBookingService.createBooking(
                user.getId(), key, resource1.getId(), START.plusSeconds(300), END
        ))
                .isInstanceOf(IdempotencyKeyMismatchException.class)
                .hasMessageContaining(key);

        assertThatThrownBy(() -> idempotentBookingService.createBooking(
                user.getId(), key, resource1.getId(), START, END.plusSeconds(300)
        ))
                .isInstanceOf(IdempotencyKeyMismatchException.class)
                .hasMessageContaining(key);

        assertThat(bookingRepository.findByResourceId(resource1.getId())).hasSize(1);
        assertThat(bookingRepository.findByResourceId(resource2.getId())).isEmpty();
    }

    @Test
    void treatsDifferentIdempotencyKeyAsIndependentAndEnforcesBookingOverlapRules() {
        User user = createTestUser("idem-svc-3@example.edu");
        Resource resource = createTestResource("Idempotent Lab 3", ResourceStatus.ACTIVE);
        String firstKey = trackKey(user.getId(), "key-independent-1");
        String overlapKey = trackKey(user.getId(), "key-independent-overlap");
        String adjacentKey = trackKey(user.getId(), "key-independent-2");

        IdempotentBookingResult first = idempotentBookingService.createBooking(
                user.getId(), firstKey, resource.getId(), START, END
        );
        assertThat(first.replayed()).isFalse();

        assertThatThrownBy(() -> idempotentBookingService.createBooking(
                user.getId(), overlapKey, resource.getId(), START, END
        ))
                .isInstanceOf(BookingConflictException.class);

        assertThat(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(
                user.getId(), overlapKey
        )).isEmpty();

        IdempotentBookingResult adjacent = idempotentBookingService.createBooking(
                user.getId(), adjacentKey, resource.getId(), END, END.plusSeconds(3600)
        );
        assertThat(adjacent.replayed()).isFalse();
        assertThat(adjacent.statusCode()).isEqualTo(201);

        assertThat(bookingRepository.findByResourceId(resource.getId())).hasSize(2);
    }

    @Test
    void rollsBackIdempotencyClaimWhenBookingCreationFails() {
        User user = createTestUser("idem-svc-4@example.edu");
        Resource maintenanceResource = createTestResource("Maintenance Lab", ResourceStatus.MAINTENANCE);
        String failedKey = trackKey(user.getId(), "key-rollback-test");

        assertThatThrownBy(() -> idempotentBookingService.createBooking(
                user.getId(), failedKey, maintenanceResource.getId(), START, END
        ))
                .isInstanceOf(ResourceNotActiveException.class)
                .hasMessageContaining("MAINTENANCE");

        assertThat(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(
                user.getId(), failedKey
        )).isEmpty();
        assertThat(bookingRepository.findByResourceId(maintenanceResource.getId())).isEmpty();
    }

    private void assertBookingSnapshotEquals(JsonNode actual, JsonNode expected) {
        assertThat(actual).isNotNull();
        assertThat(actual.size()).isEqualTo(expected.size());
        assertThat(actual.get("bookingId").longValue()).isEqualTo(expected.get("bookingId").longValue());
        assertThat(actual.get("resourceId").longValue()).isEqualTo(expected.get("resourceId").longValue());
        assertThat(actual.get("startTime").stringValue()).isEqualTo(expected.get("startTime").stringValue());
        assertThat(actual.get("endTime").stringValue()).isEqualTo(expected.get("endTime").stringValue());
        assertThat(actual.get("status").stringValue()).isEqualTo(expected.get("status").stringValue());
    }

    private User createTestUser(String email) {
        User user = userRepository.saveAndFlush(new User(
                "Idempotent Test User",
                email + "." + System.nanoTime(),
                "placeholder-password-hash",
                UserRole.STUDENT
        ));
        createdUserIds.add(user.getId());
        return user;
    }

    private Resource createTestResource(String name, ResourceStatus status) {
        Resource resource = resourceRepository.saveAndFlush(new Resource(
                name,
                ResourceCategory.LAB,
                "Test resource",
                status
        ));
        createdResourceIds.add(resource.getId());
        return resource;
    }

    private String trackKey(Long userId, String key) {
        trackedIdempotencyKeys.add(new TrackedIdempotencyKey(userId, key));
        return key;
    }

    private record TrackedIdempotencyKey(Long userId, String idempotencyKey) {
    }
}
