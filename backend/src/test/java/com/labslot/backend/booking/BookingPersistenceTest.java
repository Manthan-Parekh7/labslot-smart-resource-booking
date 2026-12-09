package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.labslot.backend.resource.Resource;
import com.labslot.backend.resource.ResourceCategory;
import com.labslot.backend.resource.ResourceStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRole;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class BookingPersistenceTest {

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void persistsAndRetrievesBookingWithAssociationsAndMappedFields() {
        User user = new User(
                "Bob Student",
                "bob.student@example.edu",
                "placeholder-password-hash",
                UserRole.STUDENT
        );
        entityManager.persist(user);

        Resource resource = new Resource(
                "Robotics Lab B",
                ResourceCategory.LAB,
                "Manipulator arm workstation",
                ResourceStatus.ACTIVE
        );
        entityManager.persist(resource);

        Instant startTime = Instant.parse("2026-12-15T10:00:00Z");
        Instant endTime = Instant.parse("2026-12-15T12:00:00Z");
        Booking booking = new Booking(user, resource, startTime, endTime);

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
        assertThat(retrieved.getStartTime()).isEqualTo(startTime);
        assertThat(retrieved.getEndTime()).isEqualTo(endTime);
        assertThat(retrieved.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(retrieved.getCreatedAt()).isNotNull();
        assertThat(retrieved.getCancelledAt()).isNull();

        Object rawStatus = entityManager
                .createNativeQuery("SELECT status FROM bookings WHERE id = :id")
                .setParameter("id", generatedBookingId)
                .getSingleResult();
        assertThat(rawStatus).isEqualTo("CONFIRMED");
    }
}
