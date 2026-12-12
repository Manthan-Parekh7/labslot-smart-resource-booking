package com.labslot.backend.auth;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Extracts and validates the authenticated database user ID from a verified {@link Jwt}.
 *
 * <p>Because authentication is stateless (no per-request DB lookup), role changes or account
 * disabling take effect for new logins immediately, while already-issued tokens remain valid
 * until expiration ({@code app.security.jwt.expiration}).
 */
public final class AuthenticatedUserIdResolver {

    private AuthenticatedUserIdResolver() {
    }

    public static Long requireUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw new BadCredentialsException("Missing JWT subject");
        }
        try {
            long userId = Long.parseLong(jwt.getSubject());
            if (userId <= 0) {
                throw new BadCredentialsException("Invalid JWT subject");
            }
            return userId;
        } catch (NumberFormatException ex) {
            throw new BadCredentialsException("Invalid JWT subject", ex);
        }
    }
}
