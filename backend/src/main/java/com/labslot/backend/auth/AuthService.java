package com.labslot.backend.auth;

import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRepository;
import com.labslot.backend.user.UserRole;
import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles student registration and credential-based login with BCrypt and signed JWT issuance.
 */
@Service
public class AuthService {

    private static final String TOKEN_TYPE_BEARER = "Bearer";
    private static final String EMAIL_UNIQUE_INDEX = "ux_users_email_lower";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional
    public AuthUserResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateEmailException();
        }

        String passwordHash = passwordEncoder.encode(request.password());
        User user = new User(request.name().trim(), normalizedEmail, passwordHash, UserRole.STUDENT);

        try {
            User saved = userRepository.saveAndFlush(user);
            return AuthUserResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            if (isDuplicateEmailViolation(ex)) {
                throw new DuplicateEmailException();
            }
            throw ex;
        }
    }

    private boolean isDuplicateEmailViolation(DataIntegrityViolationException ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof ConstraintViolationException cve) {
                return EMAIL_UNIQUE_INDEX.equalsIgnoreCase(cve.getConstraintName());
            }
            current = current.getCause();
        }
        return false;
    }

    @Transactional(readOnly = true)
    public AuthTokenResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }

        if (!user.isEnabled()) {
            throw new InvalidCredentialsException();
        }

        JwtTokenService.IssuedToken issuedToken = jwtTokenService.issueToken(user);
        return new AuthTokenResponse(
                issuedToken.tokenValue(),
                TOKEN_TYPE_BEARER,
                issuedToken.expiresInSeconds(),
                AuthUserResponse.from(user)
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
