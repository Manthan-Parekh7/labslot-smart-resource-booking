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
import java.util.ArrayList;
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

@SpringBootTest
class BookingConcurrencyTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ResourceRepository resourceRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Test
    void allowsOnlyOneBookingWhenTwoTransactionsBookSameResourceConcurrently() throws Exception {
        User user1 = userRepository.saveAndFlush(new User(
                "Concurrent User 1",
                "concurrent1." + System.nanoTime() + "@example.edu",
                "placeholder-password-hash",
                UserRole.STUDENT
        ));
        User user2 = userRepository.saveAndFlush(new User(
                "Concurrent User 2",
                "concurrent2." + System.nanoTime() + "@example.edu",
                "placeholder-password-hash",
                UserRole.FACULTY
        ));
        Resource resource = resourceRepository.saveAndFlush(new Resource(
                "Concurrent Lab",
                ResourceCategory.LAB,
                "Shared resource under contention",
                ResourceStatus.ACTIVE
        ));

        Instant start = Instant.parse("2026-12-22T10:00:00Z");
        Instant end = Instant.parse("2026-12-22T12:00:00Z");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        try {
            Callable<Result> task1 = () -> attemptBooking(readyLatch, startLatch, user1.getId(), resource.getId(), start, end);
            Callable<Result> task2 = () -> attemptBooking(readyLatch, startLatch, user2.getId(), resource.getId(), start, end);

            Future<Result> future1 = executor.submit(task1);
            Future<Result> future2 = executor.submit(task2);

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            List<Result> results = new ArrayList<>();
            results.add(future1.get(15, TimeUnit.SECONDS));
            results.add(future2.get(15, TimeUnit.SECONDS));

            long successes = results.stream().filter(r -> r.booking != null).count();
            long conflicts = results.stream().filter(r -> r.conflict != null).count();

            assertThat(successes).isEqualTo(1);
            assertThat(conflicts).isEqualTo(1);

            List<Booking> persistedBookings = bookingRepository.findByResourceId(resource.getId());
            assertThat(persistedBookings).hasSize(1);
            assertThat(persistedBookings.getFirst().getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        } finally {
            boolean terminated = shutdownAndAwait(executor);
            if (!terminated) {
                throw new IllegalStateException(
                        "Concurrent booking executor did not terminate within timeout; skipping fixture cleanup"
                );
            }
            List<Booking> createdBookings = bookingRepository.findByResourceId(resource.getId());
            bookingRepository.deleteAllInBatch(createdBookings);
            resourceRepository.deleteById(resource.getId());
            userRepository.deleteById(user1.getId());
            userRepository.deleteById(user2.getId());
        }
    }

    private Result attemptBooking(
            CountDownLatch readyLatch,
            CountDownLatch startLatch,
            Long userId,
            Long resourceId,
            Instant start,
            Instant end
    ) throws InterruptedException {
        readyLatch.countDown();
        startLatch.await();
        try {
            Booking booking = bookingService.createBooking(userId, resourceId, start, end);
            return new Result(booking, null);
        } catch (BookingConflictException ex) {
            return new Result(null, ex);
        }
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

    private record Result(Booking booking, BookingConflictException conflict) {
    }
}
