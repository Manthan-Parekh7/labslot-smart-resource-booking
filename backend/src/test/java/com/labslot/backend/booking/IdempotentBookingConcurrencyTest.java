package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.labslot.backend.resource.Resource;
import com.labslot.backend.resource.ResourceCategory;
import com.labslot.backend.resource.ResourceRepository;
import com.labslot.backend.resource.ResourceStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRepository;
import com.labslot.backend.user.UserRole;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

@SpringBootTest
class IdempotentBookingConcurrencyTest {

    private static final Instant START_TIME = Instant.parse("2026-12-28T10:00:00Z");
    private static final Instant END_TIME = Instant.parse("2026-12-28T11:00:00Z");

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

    @Test
    void replaysSameBookingWhenTwoRequestsUseSameIdempotencyKeyConcurrently() throws Exception {
        long suffix = System.nanoTime();
        User user = userRepository.saveAndFlush(new User(
                "Same Key Concurrent User",
                "idem-concurrent." + suffix + "@example.edu",
                "placeholder-password-hash",
                UserRole.STUDENT
        ));
        Resource resource = resourceRepository.saveAndFlush(new Resource(
                "Same Key Concurrent Lab " + suffix,
                ResourceCategory.LAB,
                "Resource for concurrent same-key idempotency test",
                ResourceStatus.ACTIVE
        ));
        String idempotencyKey = "concurrent-same-key-" + suffix;
        String expectedRequestHash = BookingRequestFingerprint.generate(resource.getId(), START_TIME, END_TIME);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        try {
            Callable<IdempotentBookingResult> worker = () -> {
                readyLatch.countDown();
                startLatch.await();
                return idempotentBookingService.createBooking(
                        user.getId(),
                        idempotencyKey,
                        resource.getId(),
                        START_TIME,
                        END_TIME
                );
            };

            Future<IdempotentBookingResult> future1 = executor.submit(worker);
            Future<IdempotentBookingResult> future2 = executor.submit(worker);

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            IdempotentBookingResult result1 = future1.get(15, TimeUnit.SECONDS);
            IdempotentBookingResult result2 = future2.get(15, TimeUnit.SECONDS);

            List<IdempotentBookingResult> results = List.of(result1, result2);
            assertThat(results).filteredOn(r -> !r.replayed()).hasSize(1);
            assertThat(results).filteredOn(IdempotentBookingResult::replayed).hasSize(1);

            assertThat(result1.statusCode()).isEqualTo(201);
            assertThat(result2.statusCode()).isEqualTo(201);

            assertBookingSnapshotEquals(result1.responseBody(), result2.responseBody());
            long returnedBookingId = result1.responseBody().get("bookingId").longValue();
            assertThat(result2.responseBody().get("bookingId").longValue()).isEqualTo(returnedBookingId);

            List<Booking> persistedBookings = bookingRepository.findByResourceId(resource.getId());
            assertThat(persistedBookings).hasSize(1);
            Booking persistedBooking = persistedBookings.getFirst();
            assertThat(persistedBooking.getId()).isEqualTo(returnedBookingId);
            assertThat(persistedBooking.getStartTime()).isEqualTo(START_TIME);
            assertThat(persistedBooking.getEndTime()).isEqualTo(END_TIME);
            assertThat(persistedBooking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);

            IdempotencyRecord persistedRecord = idempotencyRecordRepository
                    .findByUserIdAndIdempotencyKey(user.getId(), idempotencyKey)
                    .orElseThrow();
            assertThat(persistedRecord.getRequestHash()).isEqualTo(expectedRequestHash);
            assertThat(persistedRecord.getResponseStatus()).isEqualTo(201);
            assertBookingSnapshotEquals(persistedRecord.getResponseBody(), result1.responseBody());
        } finally {
            boolean terminated = shutdownAndAwait(executor);
            if (!terminated) {
                throw new IllegalStateException(
                        "Concurrent idempotency executor did not terminate within timeout; skipping fixture cleanup"
                );
            }
            List<Booking> createdBookings = bookingRepository.findByResourceId(resource.getId());
            if (!createdBookings.isEmpty()) {
                bookingRepository.deleteAllInBatch(createdBookings);
            }
            idempotencyRecordRepository
                    .findByUserIdAndIdempotencyKey(user.getId(), idempotencyKey)
                    .ifPresent(idempotencyRecordRepository::delete);
            resourceRepository.deleteById(resource.getId());
            userRepository.deleteById(user.getId());
        }
    }

    private void assertBookingSnapshotEquals(JsonNode actual, JsonNode expected) {
        assertThat(actual).isNotNull();
        assertThat(expected).isNotNull();
        assertThat(actual.size()).isEqualTo(5);
        assertThat(actual.size()).isEqualTo(expected.size());
        assertThat(actual.get("bookingId").longValue()).isEqualTo(expected.get("bookingId").longValue());
        assertThat(actual.get("resourceId").longValue()).isEqualTo(expected.get("resourceId").longValue());
        assertThat(actual.get("startTime").stringValue()).isEqualTo(expected.get("startTime").stringValue());
        assertThat(actual.get("endTime").stringValue()).isEqualTo(expected.get("endTime").stringValue());
        assertThat(actual.get("status").stringValue()).isEqualTo(expected.get("status").stringValue());
    }

    private boolean shutdownAndAwait(ExecutorService executor) {
        executor.shutdown();
        try {
            if (executor.awaitTermination(15, TimeUnit.SECONDS)) {
                return true;
            }
            executor.shutdownNow();
            return executor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
            return false;
        }
    }
}
