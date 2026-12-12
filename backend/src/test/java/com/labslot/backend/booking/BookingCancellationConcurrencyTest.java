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

@SpringBootTest
class BookingCancellationConcurrencyTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ResourceRepository resourceRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Test
    void allowsOnlyOneCancellationWhenTwoTransactionsCancelSameBookingConcurrently() throws Exception {
        long suffix = System.nanoTime();
        User user = userRepository.saveAndFlush(new User(
                "Cancel Concurrent User",
                "cancel-concurrent." + suffix + "@example.edu",
                "placeholder-password-hash",
                UserRole.STUDENT
        ));
        Resource resource = resourceRepository.saveAndFlush(new Resource(
                "Cancel Concurrent Lab " + suffix,
                ResourceCategory.LAB,
                "Concurrent cancellation test resource",
                ResourceStatus.ACTIVE
        ));
        Booking booking = bookingRepository.saveAndFlush(new Booking(
                user,
                resource,
                Instant.now().plusSeconds(86_400),
                Instant.now().plusSeconds(90_000)
        ));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        try {
            Callable<Result> worker = () -> {
                readyLatch.countDown();
                startLatch.await();
                try {
                    BookingResponse response = bookingService.cancelBooking(booking.getId(), user.getId(), false);
                    return new Result(response, null);
                } catch (BookingAlreadyCancelledException ex) {
                    return new Result(null, ex);
                }
            };

            Future<Result> f1 = executor.submit(worker);
            Future<Result> f2 = executor.submit(worker);

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            List<Result> results = List.of(
                    f1.get(15, TimeUnit.SECONDS),
                    f2.get(15, TimeUnit.SECONDS)
            );

            assertThat(results).filteredOn(r -> r.response != null).hasSize(1);
            assertThat(results).filteredOn(r -> r.alreadyCancelled != null).hasSize(1);

            Booking persisted = bookingRepository.findById(booking.getId()).orElseThrow();
            assertThat(persisted.getStatus()).isEqualTo(BookingStatus.CANCELLED);
            assertThat(persisted.getCancelledAt()).isNotNull();
        } finally {
            boolean terminated = shutdownAndAwait(executor);
            if (!terminated) {
                throw new IllegalStateException(
                        "Concurrent cancellation executor did not terminate within timeout; skipping fixture cleanup"
                );
            }
            bookingRepository.deleteById(booking.getId());
            resourceRepository.deleteById(resource.getId());
            userRepository.deleteById(user.getId());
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

    private record Result(BookingResponse response, BookingAlreadyCancelledException alreadyCancelled) {
    }
}
