package com.labslot.backend.auth;

import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRepository;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Validates that a verified {@link Jwt} belongs to an existing, enabled {@link User}
 * whose current database role still matches the token's {@code role} claim.
 */
public class ActiveUserJwtValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error INVALID_TOKEN_ERROR =
            new OAuth2Error("invalid_token", "Token is no longer valid for this account", null);

    private final UserRepository userRepository;

    public ActiveUserJwtValidator(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        Long userId = parsePositiveUserId(jwt.getSubject());
        if (userId == null) {
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_ERROR);
        }

        User user = userRepository.findById(userId).orElse(null);
        if (user == null || !user.isEnabled()) {
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_ERROR);
        }

        String tokenRole = jwt.getClaimAsString(JwtTokenService.ROLE_CLAIM);
        if (tokenRole == null || !user.getRole().name().equals(tokenRole)) {
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_ERROR);
        }

        return OAuth2TokenValidatorResult.success();
    }

    private Long parsePositiveUserId(String subject) {
        if (subject == null || subject.isBlank()) {
            return null;
        }
        try {
            long parsed = Long.parseLong(subject);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
