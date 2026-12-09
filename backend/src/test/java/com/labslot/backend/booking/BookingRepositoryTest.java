package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.labslot.backend.resource.Resource;
import com.labslot.backend.resource.ResourceCategory;
import com.labslot.backend.resource.ResourceRepository;
import com.labslot.backend.resource.ResourceStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRepository;
import com.labslot.backend.user.UserRole;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class BookingRepositoryTest {

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ResourceRepository resourceRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void queriesBookingsByUserOrderResourceAndStatus() throws InterruptedException {
        User user = userRepository.save(new User(
                "Carol Faculty",
                "carol.faculty@example.edu",
                "placeholder-password-hash",
                UserRole.FACULTY
        ));
        Resource primaryResource = resourceRepository.save(new Resource(
                "DSLR Camera Kit",
                ResourceCategory.CAMERA,
                "Full-frame kit",
                ResourceStatus.ACTIVE
        ));
        Resource secondaryResource = resourceRepository.save(new Resource(
                "Portable Laptop 4",
                ResourceCategory.LAPTOP,
                "Ubuntu workstation",
                ResourceStatus.ACTIVE
        ));

        Booking olderBooking = bookingRepository.saveAndFlush(new Booking(
                user,
                primaryResource,
                Instant.parse("2026-12-20T09:00:00Z"),
                Instant.parse("2026-12-20T10:00:00Z"),
                BookingStatus.CANCELLED
        ));

        Thread.sleep(2);

        Booking newerBooking = bookingRepository.saveAndFlush(new Booking(
                user,
                secondaryResource,
                Instant.parse("2026-12-20T11:00:00Z"),
                Instant.parse("2026-12-20T12:00:00Z"),
                BookingStatus.CONFIRMED
        ));
        entityManager.clear();

        List<Booking> userBookings = bookingRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
        assertThat(userBookings)
                .extracting(Booking::getId)
                .containsExactly(newerBooking.getId(), olderBooking.getId());

        List<Booking> primaryResourceBookings = bookingRepository.findByResourceId(primaryResource.getId());
        assertThat(primaryResourceBookings)
                .extracting(Booking::getId)
                .containsExactly(olderBooking.getId());

        List<Booking> confirmedBookings = bookingRepository.findByStatus(BookingStatus.CONFIRMED);
        assertThat(confirmedBookings)
                .extracting(Booking::getId)
                .contains(newerBooking.getId())
                .doesNotContain(olderBooking.getId());
    }
}
