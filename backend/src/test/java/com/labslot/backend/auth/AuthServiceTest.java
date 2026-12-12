package com.labslot.backend.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRepository;
import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    @Test
    void translatesDuplicateEmailConstraintViolationToDuplicateEmailException() {
        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        JwtTokenService jwtTokenService = mock(JwtTokenService.class);
        AuthService authService = new AuthService(userRepository, passwordEncoder, jwtTokenService);

        when(userRepository.existsByEmailIgnoreCase("race@example.edu")).thenReturn(false);
        when(passwordEncoder.encode("StrongPass123")).thenReturn("$2a$10$hash");
        ConstraintViolationException cve = new ConstraintViolationException(
                "duplicate key",
                new SQLException("duplicate key", "23505"),
                "ux_users_email_lower"
        );
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate email", cve));

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Race User", "race@example.edu", "StrongPass123")
        )).isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void preservesUnrelatedDataIntegrityViolation() {
        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        JwtTokenService jwtTokenService = mock(JwtTokenService.class);
        AuthService authService = new AuthService(userRepository, passwordEncoder, jwtTokenService);

        when(userRepository.existsByEmailIgnoreCase("other@example.edu")).thenReturn(false);
        when(passwordEncoder.encode("StrongPass123")).thenReturn("$2a$10$hash");
        ConstraintViolationException cve = new ConstraintViolationException(
                "check constraint failed",
                new SQLException("check failed", "23514"),
                "chk_users_role"
        );
        DataIntegrityViolationException dive = new DataIntegrityViolationException("unrelated error", cve);
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(dive);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Other User", "other@example.edu", "StrongPass123")
        ))
                .isSameAs(dive)
                .isNotInstanceOf(DuplicateEmailException.class);
    }
}
