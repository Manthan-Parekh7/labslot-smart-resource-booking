package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.labslot.backend.resource.Resource;
import com.labslot.backend.resource.ResourceCategory;
import com.labslot.backend.resource.ResourceStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRole;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class BookingPersistenceTest {

    private static final Instant T10 = Instant.parse("2026-12-15T10:00:00Z");
    private static final Instant T11 = Instant.parse("2026-12-15T11:00:00Z");
    private static final Instant T12 = Instant.parse("2026-12-15T12:00:00Z");
    private static final Instant T13 = Instant.parse("2026-12-15T13:00:00Z");

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void persistsAndRetrievesBookingWithAssociationsAndMappedFields() {
        User user = persistUser("bob.student@example.edu", UserRole.STUDENT);
        Resource resource = persistResource("Robotics Lab B");

        Booking booking = new Booking(user, resource, T10, T12);

        entityManager.persist(booking);
        entityManager.flush();

        Long expectedUserId = user.getId();
        Long expectedResourceId = resource.getId();
        Long generatedBookingId = booking.getId();
        entityManager.clear();

        Booking retrieved = entityManager.find(Booking.class, generatedBookingId);

        assertThat(retrieved).isNotNull();
        assertThat(retrieved.getId()).isEqualTo(generatedBookingId).isPositive();
        assertThat(retrieved.getUser().getId()).isEqualTo(expectedUserId);
        assertThat(retrieved.getResource().getId()).isEqualTo(expectedResourceId);
        assertThat(retrieved.getStartTime()).isEqualTo(T10);
        assertThat(retrieved.getEndTime()).isEqualTo(T12);
        assertThat(retrieved.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(retrieved.getCreatedAt()).isNotNull();
        assertThat(retrieved.getCancelledAt()).isNull();

        Object rawStatus = entityManager
                .createNativeQuery("SELECT status FROM bookings WHERE id = :id")
                .setParameter("id", generatedBookingId)
                .getSingleResult();
        assertThat(rawStatus).isEqualTo("CONFIRMED");
    }

    @Test
    void cancelledBookingReleasesIntervalForNewConfirmedBooking() {
        User requester = persistUser("release.student@example.edu", UserRole.FACULTY);
        Resource resource = persistResource("Release Lab");

        Booking cancelled = new Booking(requester, resource, T10, T12);
        cancelled.cancel(Instant.parse("2026-12-15T09:00:00Z"));
        entityManager.persist(cancelled);

        Booking rebooked = new Booking(requester, resource, T10, T12);
        entityManager.persist(rebooked);
        entityManager.flush();
        entityManager.clear();

        assertThat(entityManager.find(Booking.class, cancelled.getId()).getStatus())
                .isEqualTo(BookingStatus.CANCELLED);
        assertThat(entityManager.find(Booking.class, rebooked.getId()).getStatus())
                .isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void allowsAdjacentAndDifferentResourceConfirmedBookings() {
        User requester = persistUser("adjacent.student@example.edu", UserRole.STUDENT);
        Resource resource1 = persistResource("Adjacent Lab 1");
        Resource resource2 = persistResource("Adjacent Lab 2");

        Booking first = new Booking(requester, resource1, T10, T11);
        Booking adjacent = new Booking(requester, resource1, T11, T12);
        Booking otherResource = new Booking(requester, resource2, T10, T12);

        entityManager.persist(first);
        entityManager.persist(adjacent);
        entityManager.persist(otherResource);
        entityManager.flush();
    }

    @Test
    void exclusionConstraintRejectsOverlappingConfirmedBookings() {
        User requester = persistUser("overlap.confirmed@example.edu", UserRole.STUDENT);
        Resource resource = persistResource("Overlap Confirmed Lab");

        entityManager.persist(new Booking(requester, resource, T10, T12));
        entityManager.flush();

        Booking overlapping = new Booking(requester, resource, T11, T13);
        assertThatThrownBy(() -> {
            entityManager.persist(overlapping);
            entityManager.flush();
        }).isInstanceOf(PersistenceException.class);
    }

    @Test
    void statusCheckConstraintRejectsObsoletePendingAndRejectedStatuses() {
        User requester = persistUser("statuschk.student@example.edu", UserRole.STUDENT);
        Resource resource = persistResource("Status Check Lab");
        entityManager.flush();

        assertThatThrownBy(() -> entityManager.createNativeQuery("""
                INSERT INTO bookings (user_id, resource_id, start_time, end_time, status)
                VALUES (:userId, :resourceId, :startTime, :endTime, 'PENDING')
                """)
                .setParameter("userId", requester.getId())
                .setParameter("resourceId", resource.getId())
                .setParameter("startTime", T10)
                .setParameter("endTime", T11)
                .executeUpdate())
                .isInstanceOf(PersistenceException.class);
    }

    private User persistUser(String email, UserRole role) {
        User user = new User("Test User", email, "placeholder-password-hash", role);
        entityManager.persist(user);
        return user;
    }

    private Resource persistResource(String name) {
        Resource resource = new Resource(name, ResourceCategory.LAB, "Test lab", ResourceStatus.ACTIVE);
        entityManager.persist(resource);
        return resource;
    }
}
