package com.labslot.backend.user;

import static org.assertj.core.api.Assertions.assertThat;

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
class UserAdminConcurrencyTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Test
    void preventsConcurrentDemotionAndDeactivationFromRemovingLastActiveAdmin() throws Exception {
        long suffix = System.nanoTime();
        User adminA = userRepository.saveAndFlush(new User(
                "Concurrent Admin A",
                "admin-a." + suffix + "@example.edu",
                "placeholder-password-hash",
                UserRole.ADMIN
        ));
        User adminB = userRepository.saveAndFlush(new User(
                "Concurrent Admin B",
                "admin-b." + suffix + "@example.edu",
                "placeholder-password-hash",
                UserRole.ADMIN
        ));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        try {
            // Admin A tries to demote Admin B while Admin B simultaneously tries to deactivate Admin A.
            Callable<Result> taskDemoteB = () -> {
                readyLatch.countDown();
                startLatch.await();
                try {
                    UserResponse updated = userService.changeUserRole(adminA.getId(), adminB.getId(), UserRole.STUDENT);
                    return new Result(updated, null);
                } catch (UserManagementConflictException ex) {
                    return new Result(null, ex);
                }
            };

            Callable<Result> taskDisableA = () -> {
                readyLatch.countDown();
                startLatch.await();
                try {
                    UserResponse updated = userService.updateUserStatus(adminB.getId(), adminA.getId(), false);
                    return new Result(updated, null);
                } catch (UserManagementConflictException ex) {
                    return new Result(null, ex);
                }
            };

            Future<Result> f1 = executor.submit(taskDemoteB);
            Future<Result> f2 = executor.submit(taskDisableA);

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            List<Result> results = List.of(
                    f1.get(15, TimeUnit.SECONDS),
                    f2.get(15, TimeUnit.SECONDS)
            );

            assertThat(results).filteredOn(r -> r.response != null).hasSize(1);
            assertThat(results).filteredOn(r -> r.conflict != null).hasSize(1);

            User persistedA = userRepository.findById(adminA.getId()).orElseThrow();
            User persistedB = userRepository.findById(adminB.getId()).orElseThrow();
            long remainingActiveAdmins = List.of(persistedA, persistedB).stream()
                    .filter(u -> u.getRole() == UserRole.ADMIN && u.isEnabled())
                    .count();
            assertThat(remainingActiveAdmins).isEqualTo(1L);
        } finally {
            boolean terminated = shutdownAndAwait(executor);
            if (!terminated) {
                throw new IllegalStateException(
                        "Concurrent admin test executor did not terminate within timeout; skipping cleanup"
                );
            }
            userRepository.deleteById(adminA.getId());
            userRepository.deleteById(adminB.getId());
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

    private record Result(UserResponse response, UserManagementConflictException conflict) {
    }
}
