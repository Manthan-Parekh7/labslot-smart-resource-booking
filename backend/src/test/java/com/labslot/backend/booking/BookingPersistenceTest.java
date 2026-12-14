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
    private static final Instant REVIEWED_AT = Instant.parse("2026-12-14T15:00:00Z");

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
        assertThat(retrieved.getReviewedBy()).isNull();
        assertThat(retrieved.getReviewedAt()).isNull();
        assertThat(retrieved.getRejectionReason()).isNull();

        Object rawStatus = entityManager
                .createNativeQuery("SELECT status FROM bookings WHERE id = :id")
                .setParameter("id", generatedBookingId)
                .getSingleResult();
        assertThat(rawStatus).isEqualTo("CONFIRMED");
    }

    @Test
    void persistsAllFourStatusesAndReviewMetadataAndAllowsReleasedSlotReuse() {
        User requester = persistUser("requester.all@example.edu", UserRole.FACULTY);
        User admin = persistUser("reviewer.all@example.edu", UserRole.ADMIN);
        Resource resource = persistResource("Status Matrix Lab");

        Booking pending = new Booking(requester, resource, T10, T11, BookingStatus.PENDING);
        Booking confirmed = new Booking(requester, resource, T11, T12, BookingStatus.PENDING);
        confirmed.approve(admin, REVIEWED_AT);
        Booking rejected = new Booking(requester, resource, T10, T11, BookingStatus.PENDING);
        rejected.reject(admin, REVIEWED_AT, "Maintenance scheduled");
        Booking cancelled = new Booking(requester, resource, T10, T11, BookingStatus.CONFIRMED);
        cancelled.cancel(Instant.parse("2026-12-15T09:00:00Z"));

        entityManager.persist(pending);
        entityManager.persist(confirmed);
        entityManager.persist(rejected);
        entityManager.persist(cancelled);
        entityManager.flush();
        entityManager.clear();

        Booking reloadedConfirmed = entityManager.find(Booking.class, confirmed.getId());
        assertThat(reloadedConfirmed.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(reloadedConfirmed.getReviewedBy().getId()).isEqualTo(admin.getId());
        assertThat(reloadedConfirmed.getReviewedAt()).isEqualTo(REVIEWED_AT);
        assertThat(reloadedConfirmed.getRejectionReason()).isNull();

        Booking reloadedRejected = entityManager.find(Booking.class, rejected.getId());
        assertThat(reloadedRejected.getStatus()).isEqualTo(BookingStatus.REJECTED);
        assertThat(reloadedRejected.getReviewedBy().getId()).isEqualTo(admin.getId());
        assertThat(reloadedRejected.getReviewedAt()).isEqualTo(REVIEWED_AT);
        assertThat(reloadedRejected.getRejectionReason()).isEqualTo("Maintenance scheduled");

        assertThat(entityManager.find(Booking.class, pending.getId()).getStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(entityManager.find(Booking.class, cancelled.getId()).getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void allowsAdjacentAndDifferentResourceBookingsWithPendingAndConfirmed() {
        User requester = persistUser("adjacent.student@example.edu", UserRole.STUDENT);
        Resource resource1 = persistResource("Adjacent Lab 1");
        Resource resource2 = persistResource("Adjacent Lab 2");

        Booking firstPending = new Booking(requester, resource1, T10, T11, BookingStatus.PENDING);
        Booking adjacentConfirmed = new Booking(requester, resource1, T11, T12, BookingStatus.CONFIRMED);
        Booking otherResourcePending = new Booking(requester, resource2, T10, T12, BookingStatus.PENDING);

        entityManager.persist(firstPending);
        entityManager.persist(adjacentConfirmed);
        entityManager.persist(otherResourcePending);
        entityManager.flush();
    }

    @Test
    void exclusionConstraintRejectsOverlappingPendingBookings() {
        User requester = persistUser("overlap.pending@example.edu", UserRole.STUDENT);
        Resource resource = persistResource("Overlap Pending Lab");

        entityManager.persist(new Booking(requester, resource, T10, T12, BookingStatus.PENDING));
        entityManager.flush();

        Booking overlappingPending = new Booking(requester, resource, T11, T13, BookingStatus.PENDING);
        assertThatThrownBy(() -> {
            entityManager.persist(overlappingPending);
            entityManager.flush();
        }).isInstanceOf(PersistenceException.class);
    }

    @Test
    void exclusionConstraintRejectsOverlappingPendingAndConfirmedBookings() {
        User requester = persistUser("overlap.mixed@example.edu", UserRole.STUDENT);
        Resource resource = persistResource("Overlap Mixed Lab");

        entityManager.persist(new Booking(requester, resource, T10, T12, BookingStatus.PENDING));
        entityManager.flush();

        Booking overlappingConfirmed = new Booking(requester, resource, T11, T13, BookingStatus.CONFIRMED);
        assertThatThrownBy(() -> {
            entityManager.persist(overlappingConfirmed);
            entityManager.flush();
        }).isInstanceOf(PersistenceException.class);
    }

    @Test
    void foreignKeyRestrictsDeletingReviewingAdministrator() {
        User requester = persistUser("fk.student@example.edu", UserRole.STUDENT);
        User admin = persistUser("fk.admin@example.edu", UserRole.ADMIN);
        Resource resource = persistResource("FK Reviewer Lab");

        Booking reviewed = new Booking(requester, resource, T10, T11, BookingStatus.PENDING);
        reviewed.approve(admin, REVIEWED_AT);
        entityManager.persist(reviewed);
        entityManager.flush();

        assertThatThrownBy(() -> entityManager.createNativeQuery("DELETE FROM users WHERE id = :id")
                .setParameter("id", admin.getId())
                .executeUpdate())
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void rejectsReviewedByWithoutReviewedAt() {
        User requester = persistUser("pair1.student@example.edu", UserRole.STUDENT);
        User admin = persistUser("pair1.admin@example.edu", UserRole.ADMIN);
        Resource resource = persistResource("Pair 1 Lab");
        entityManager.flush();

        assertThatThrownBy(() -> entityManager.createNativeQuery("""
                INSERT INTO bookings (user_id, resource_id, start_time, end_time, status, reviewed_by, reviewed_at)
                VALUES (:userId, :resourceId, :startTime, :endTime, 'CONFIRMED', :reviewedBy, NULL)
                """)
                .setParameter("userId", requester.getId())
                .setParameter("resourceId", resource.getId())
                .setParameter("startTime", T10)
                .setParameter("endTime", T11)
                .setParameter("reviewedBy", admin.getId())
                .executeUpdate())
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void rejectsReviewedAtWithoutReviewedBy() {
        User requester = persistUser("pair2.student@example.edu", UserRole.STUDENT);
        Resource resource = persistResource("Pair 2 Lab");
        entityManager.flush();

        assertThatThrownBy(() -> entityManager.createNativeQuery("""
                INSERT INTO bookings (user_id, resource_id, start_time, end_time, status, reviewed_by, reviewed_at)
                VALUES (:userId, :resourceId, :startTime, :endTime, 'CONFIRMED', NULL, :reviewedAt)
                """)
                .setParameter("userId", requester.getId())
                .setParameter("resourceId", resource.getId())
                .setParameter("startTime", T10)
                .setParameter("endTime", T11)
                .setParameter("reviewedAt", REVIEWED_AT)
                .executeUpdate())
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void rejectsRejectionReasonOnNonRejectedBooking() {
        User requester = persistUser("reason.student@example.edu", UserRole.STUDENT);
        Resource resource = persistResource("Reason Lab");
        entityManager.flush();

        assertThatThrownBy(() -> entityManager.createNativeQuery("""
                INSERT INTO bookings (user_id, resource_id, start_time, end_time, status, rejection_reason)
                VALUES (:userId, :resourceId, :startTime, :endTime, 'CONFIRMED', 'Should not exist')
                """)
                .setParameter("userId", requester.getId())
                .setParameter("resourceId", resource.getId())
                .setParameter("startTime", T10)
                .setParameter("endTime", T11)
                .executeUpdate())
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void rejectsBlankRejectionReasonOnRejectedBooking() {
        User requester = persistUser("blankreason.student@example.edu", UserRole.STUDENT);
        User admin = persistUser("blankreason.admin@example.edu", UserRole.ADMIN);
        Resource resource = persistResource("Blank Reason Lab");
        entityManager.flush();

        assertThatThrownBy(() -> entityManager.createNativeQuery("""
                INSERT INTO bookings (user_id, resource_id, start_time, end_time, status, reviewed_by, reviewed_at, rejection_reason)
                VALUES (:userId, :resourceId, :startTime, :endTime, 'REJECTED', :reviewedBy, :reviewedAt, '   ')
                """)
                .setParameter("userId", requester.getId())
                .setParameter("resourceId", resource.getId())
                .setParameter("startTime", T10)
                .setParameter("endTime", T11)
                .setParameter("reviewedBy", admin.getId())
                .setParameter("reviewedAt", REVIEWED_AT)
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
