package com.labslot.backend.user;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class UserPersistenceTest {

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void persistsAndRetrievesUserWithAllMappedFields() {
        User user = new User(
                "Alice Researcher",
                "alice.researcher@example.edu",
                "placeholder-password-hash",
                UserRole.FACULTY
        );

        entityManager.persist(user);
        entityManager.flush();
        Long generatedId = user.getId();
        entityManager.clear();

        User retrieved = entityManager.find(User.class, generatedId);

        assertThat(retrieved).isNotNull();
        assertThat(retrieved.getId()).isEqualTo(generatedId).isPositive();
        assertThat(retrieved.getName()).isEqualTo("Alice Researcher");
        assertThat(retrieved.getEmail()).isEqualTo("alice.researcher@example.edu");
        assertThat(retrieved.getPasswordHash()).isEqualTo("placeholder-password-hash");
        assertThat(retrieved.getRole()).isEqualTo(UserRole.FACULTY);
        assertThat(retrieved.isEnabled()).isTrue();
        assertThat(retrieved.getCreatedAt()).isNotNull();
    }
}
