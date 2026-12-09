package com.labslot.backend.user;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void findsAndChecksExistenceByEmailIgnoreCase() {
        User saved = userRepository.saveAndFlush(new User(
                "Case Test User",
                "Case.User@Example.Edu",
                "placeholder-password-hash",
                UserRole.STUDENT
        ));
        entityManager.clear();

        Optional<User> foundLower = userRepository.findByEmailIgnoreCase("case.user@example.edu");
        Optional<User> foundUpper = userRepository.findByEmailIgnoreCase("CASE.USER@EXAMPLE.EDU");
        Optional<User> notFound = userRepository.findByEmailIgnoreCase("missing.user@example.edu");

        assertThat(foundLower).isPresent();
        assertThat(foundLower.get().getId()).isEqualTo(saved.getId());
        assertThat(foundUpper).isPresent();
        assertThat(foundUpper.get().getId()).isEqualTo(saved.getId());
        assertThat(notFound).isEmpty();

        assertThat(userRepository.existsByEmailIgnoreCase("case.user@example.edu")).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCase("CASE.USER@EXAMPLE.EDU")).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCase("missing.user@example.edu")).isFalse();
    }
}
