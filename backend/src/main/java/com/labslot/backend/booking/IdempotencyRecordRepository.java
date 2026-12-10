package com.labslot.backend.booking;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spring Data JPA repository for {@link IdempotencyRecord} entities.
 */
public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, Long> {

    @Modifying
    @Transactional(propagation = Propagation.MANDATORY)
    @Query(
            value = """
                    INSERT INTO idempotency_records (user_id, idempotency_key, request_hash, created_at)
                    VALUES (:userId, :idempotencyKey, :requestHash, CURRENT_TIMESTAMP)
                    ON CONFLICT (user_id, idempotency_key) DO NOTHING
                    """,
            nativeQuery = true
    )
    int claimKey(
            @Param("userId") Long userId,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("requestHash") String requestHash
    );

    Optional<IdempotencyRecord> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);
}
