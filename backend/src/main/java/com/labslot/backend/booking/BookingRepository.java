package com.labslot.backend.booking;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b JOIN FETCH b.resource WHERE b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"resource"})
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findDetailedById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"resource"})
    Page<Booking> findByUserId(Long userId, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"resource"})
    Page<Booking> findAll(Pageable pageable);

    List<Booking> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<Booking> findByResourceId(Long resourceId);

    List<Booking> findByStatus(BookingStatus status);
}
