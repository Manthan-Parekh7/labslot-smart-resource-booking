package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.labslot.backend.resource.Resource;
import com.labslot.backend.resource.ResourceCategory;
import com.labslot.backend.resource.ResourceNotActiveException;
import com.labslot.backend.resource.ResourceNotFoundException;
import com.labslot.backend.resource.ResourceRepository;
import com.labslot.backend.resource.ResourceStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserNotFoundException;
import com.labslot.backend.user.UserRepository;
import com.labslot.backend.user.UserRole;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class BookingServiceTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ResourceRepository resourceRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void createsBookingSuccessfullyForActiveResource() {
        User user = saveUser("student1@example.edu");
        Resource resource = saveResource("Physics Lab", ResourceStatus.ACTIVE);
        Instant start = Instant.parse("2026-12-20T09:00:00Z");
        Instant end = Instant.parse("2026-12-20T10:00:00Z");

        Booking created = bookingService.createBooking(user.getId(), resource.getId(), start, end);
        entityManager.flush();
        entityManager.clear();

        Booking reloaded = bookingRepository.findById(created.getId()).orElseThrow();
        assertThat(reloaded.getUser().getId()).isEqualTo(user.getId());
        assertThat(reloaded.getResource().getId()).isEqualTo(resource.getId());
        assertThat(reloaded.getStartTime()).isEqualTo(start);
        assertThat(reloaded.getEndTime()).isEqualTo(end);
        assertThat(reloaded.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(reloaded.getCreatedAt()).isNotNull();
        assertThat(reloaded.getCancelledAt()).isNull();
    }

    @Test
    void rejectsInvalidTimeIntervals() {
        User user = saveUser("student2@example.edu");
        Resource resource = saveResource("Chemistry Lab", ResourceStatus.ACTIVE);
        Instant time = Instant.parse("2026-12-20T09:00:00Z");

        assertThatThrownBy(() -> bookingService.createBooking(user.getId(), resource.getId(), time, time))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("startTime");

        assertThatThrownBy(() -> bookingService.createBooking(
                user.getId(), resource.getId(), time.plusSeconds(3600), time
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("startTime");
    }

    @Test
    void rejectsMissingUser() {
        Resource resource = saveResource("Biology Lab", ResourceStatus.ACTIVE);
        Instant start = Instant.parse("2026-12-20T09:00:00Z");
        Instant end = Instant.parse("2026-12-20T10:00:00Z");

        assertThatThrownBy(() -> bookingService.createBooking(999_999L, resource.getId(), start, end))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessageContaining("999999");
    }

    @Test
    void rejectsMissingResource() {
        User user = saveUser("student3@example.edu");
        Instant start = Instant.parse("2026-12-20T09:00:00Z");
        Instant end = Instant.parse("2026-12-20T10:00:00Z");

        assertThatThrownBy(() -> bookingService.createBooking(user.getId(), 999_999L, start, end))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999999");
    }

    @Test
    void rejectsMaintenanceAndInactiveResources() {
        User user = saveUser("student4@example.edu");
        Resource maintenance = saveResource("Maint Lab", ResourceStatus.MAINTENANCE);
        Resource inactive = saveResource("Inactive Lab", ResourceStatus.INACTIVE);
        Instant start = Instant.parse("2026-12-20T09:00:00Z");
        Instant end = Instant.parse("2026-12-20T10:00:00Z");

        assertThatThrownBy(() -> bookingService.createBooking(user.getId(), maintenance.getId(), start, end))
                .isInstanceOf(ResourceNotActiveException.class)
                .hasMessageContaining("MAINTENANCE");

        assertThatThrownBy(() -> bookingService.createBooking(user.getId(), inactive.getId(), start, end))
                .isInstanceOf(ResourceNotActiveException.class)
                .hasMessageContaining("INACTIVE");
    }

    @Test
    void rejectsOverlappingConfirmedBooking() {
        User user1 = saveUser("student5@example.edu");
        User user2 = saveUser("student6@example.edu");
        Resource resource = saveResource("Robotics Lab", ResourceStatus.ACTIVE);

        bookingService.createBooking(
                user1.getId(),
                resource.getId(),
                Instant.parse("2026-12-20T10:00:00Z"),
                Instant.parse("2026-12-20T12:00:00Z")
        );
        entityManager.flush();

        assertThatThrownBy(() -> bookingService.createBooking(
                user2.getId(),
                resource.getId(),
                Instant.parse("2026-12-20T11:00:00Z"),
                Instant.parse("2026-12-20T13:00:00Z")
        ))
                .isInstanceOf(BookingConflictException.class);
    }

    @Test
    void allowsAdjacentBookingIntervals() {
        User user1 = saveUser("student7@example.edu");
        User user2 = saveUser("student8@example.edu");
        Resource resource = saveResource("Optics Bench", ResourceStatus.ACTIVE);

        Booking first = bookingService.createBooking(
                user1.getId(),
                resource.getId(),
                Instant.parse("2026-12-20T10:00:00Z"),
                Instant.parse("2026-12-20T11:00:00Z")
        );
        Booking second = bookingService.createBooking(
                user2.getId(),
                resource.getId(),
                Instant.parse("2026-12-20T11:00:00Z"),
                Instant.parse("2026-12-20T12:00:00Z")
        );
        entityManager.flush();

        assertThat(first.getId()).isNotNull();
        assertThat(second.getId()).isNotNull().isNotEqualTo(first.getId());
    }

    @Test
    void allowsBookingWhenOverlappingBookingIsCancelled() {
        User user1 = saveUser("student9@example.edu");
        User user2 = saveUser("student10@example.edu");
        Resource resource = saveResource("Laser Lab", ResourceStatus.ACTIVE);
        Instant start = Instant.parse("2026-12-20T14:00:00Z");
        Instant end = Instant.parse("2026-12-20T16:00:00Z");

        bookingRepository.saveAndFlush(new Booking(user1, resource, start, end, BookingStatus.CANCELLED));

        Booking confirmed = bookingService.createBooking(user2.getId(), resource.getId(), start, end);
        entityManager.flush();

        assertThat(confirmed.getId()).isNotNull();
        assertThat(confirmed.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    private User saveUser(String email) {
        return userRepository.saveAndFlush(new User(
                "Test User",
                email,
                "placeholder-password-hash",
                UserRole.STUDENT
        ));
    }

    private Resource saveResource(String name, ResourceStatus status) {
        return resourceRepository.saveAndFlush(new Resource(
                name,
                ResourceCategory.LAB,
                "Test description",
                status
        ));
    }
}
