package com.labslot.backend.booking;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link Booking} entities.
 */
public interface BookingRepository extends JpaRepository<Booking, Long> {

    @Query("""
            SELECT (COUNT(b) > 0)
            FROM Booking b
            WHERE b.resource.id = :resourceId
              AND b.status = com.labslot.backend.booking.BookingStatus.CONFIRMED
              AND b.startTime < :endTime
              AND b.endTime > :startTime
            """)
    boolean existsOverlappingConfirmedBooking(
            @Param("resourceId") Long resourceId,
            @Param("startTime") Instant startTime,
            @Param("endTime") Instant endTime
    );

    List<Booking> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<Booking> findByResourceId(Long resourceId);

    List<Booking> findByStatus(BookingStatus status);
}
