package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRepository;
import com.labslot.backend.user.UserRole;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@Transactional
class IdempotencyRecordPersistenceTest {

    private static final String SAMPLE_HASH = "a".repeat(64);
    private static final String OTHER_HASH = "b".repeat(64);

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private UserRepository userRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void persistsAndReloadsIdempotencyRecordWithJsonbBodyUserAndTimestamp() {
        User user = saveUser("idem1@example.edu");
        JsonNode responseBody = objectMapper.createObjectNode()
                .put("bookingId", 42L)
                .put("status", "CONFIRMED");

        IdempotencyRecord record = new IdempotencyRecord(
                user,
                "key-persist-1",
                SAMPLE_HASH,
                201,
                responseBody
        );

        entityManager.persist(record);
        entityManager.flush();
        Long recordId = record.getId();
        entityManager.clear();

        IdempotencyRecord reloaded = entityManager.find(IdempotencyRecord.class, recordId);

        assertThat(reloaded).isNotNull();
        assertThat(reloaded.getId()).isEqualTo(recordId).isPositive();
        assertThat(reloaded.getUser().getId()).isEqualTo(user.getId());
        assertThat(reloaded.getIdempotencyKey()).isEqualTo("key-persist-1");
        assertThat(reloaded.getRequestHash()).isEqualTo(SAMPLE_HASH);
        assertThat(reloaded.getResponseStatus()).isEqualTo(201);
        assertThat(reloaded.getResponseBody()).isNotNull();
        assertThat(reloaded.getResponseBody().get("bookingId").longValue()).isEqualTo(42L);
        assertThat(reloaded.getResponseBody().get("status").stringValue()).isEqualTo("CONFIRMED");
        assertThat(reloaded.getCreatedAt()).isNotNull();
    }

    @Test
    void claimsNewKeyOnceAndReturnsZeroOnDuplicateClaimForSameUser() {
        User user = saveUser("idem2@example.edu");

        int firstClaim = idempotencyRecordRepository.claimKey(user.getId(), "key-claim-1", SAMPLE_HASH);
        int duplicateClaim = idempotencyRecordRepository.claimKey(user.getId(), "key-claim-1", OTHER_HASH);

        assertThat(firstClaim).isEqualTo(1);
        assertThat(duplicateClaim).isZero();

        Optional<IdempotencyRecord> found = idempotencyRecordRepository.findByUserIdAndIdempotencyKey(
                user.getId(),
                "key-claim-1"
        );
        assertThat(found).isPresent();
        assertThat(found.get().getRequestHash()).isEqualTo(SAMPLE_HASH);
        assertThat(found.get().getResponseStatus()).isNull();
        assertThat(found.get().getResponseBody()).isNull();
        assertThat(found.get().getCreatedAt()).isNotNull();
    }

    @Test
    void allowsTwoDifferentUsersToClaimSameIdempotencyKeyIndependently() {
        User user1 = saveUser("idem3a@example.edu");
        User user2 = saveUser("idem3b@example.edu");

        int claim1 = idempotencyRecordRepository.claimKey(user1.getId(), "shared-key", SAMPLE_HASH);
        int claim2 = idempotencyRecordRepository.claimKey(user2.getId(), "shared-key", OTHER_HASH);

        assertThat(claim1).isEqualTo(1);
        assertThat(claim2).isEqualTo(1);

        assertThat(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(user1.getId(), "shared-key"))
                .isPresent()
                .get()
                .extracting(IdempotencyRecord::getRequestHash)
                .isEqualTo(SAMPLE_HASH);

        assertThat(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(user2.getId(), "shared-key"))
                .isPresent()
                .get()
                .extracting(IdempotencyRecord::getRequestHash)
                .isEqualTo(OTHER_HASH);
    }

    @Test
    void enforcesUniqueConstraintOnUserAndIdempotencyKey() {
        User user = saveUser("idem4@example.edu");
        entityManager.persist(new IdempotencyRecord(user, "unique-key", SAMPLE_HASH));
        entityManager.flush();

        assertThatThrownBy(() -> {
            entityManager.persist(new IdempotencyRecord(user, "unique-key", OTHER_HASH));
            entityManager.flush();
        })
                .isInstanceOf(ConstraintViolationException.class)
                .hasMessageContaining("uq_idempotency_user_key");
    }

    @Test
    void rejectsResponseStatusWithoutResponseBody() {
        User user = saveUser("idem5@example.edu");

        assertThatThrownBy(() -> {
            entityManager.persist(new IdempotencyRecord(user, "partial-status-key", SAMPLE_HASH, 201, null));
            entityManager.flush();
        })
                .isInstanceOf(ConstraintViolationException.class)
                .hasMessageContaining("chk_idempotency_response_pair");
    }

    @Test
    void rejectsResponseBodyWithoutResponseStatus() {
        User user = saveUser("idem6@example.edu");
        JsonNode body = objectMapper.createObjectNode().put("status", "CONFIRMED");

        assertThatThrownBy(() -> {
            entityManager.persist(new IdempotencyRecord(user, "partial-body-key", SAMPLE_HASH, null, body));
            entityManager.flush();
        })
                .isInstanceOf(ConstraintViolationException.class)
                .hasMessageContaining("chk_idempotency_response_pair");
    }

    private User saveUser(String email) {
        return userRepository.saveAndFlush(new User(
                "Idempotency Test User",
                email,
                "placeholder-password-hash",
                UserRole.STUDENT
        ));
    }
}
