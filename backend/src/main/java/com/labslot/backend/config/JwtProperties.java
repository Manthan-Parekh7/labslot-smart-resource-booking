package com.labslot.backend.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Validated JWT configuration properties loaded from {@code app.security.jwt.*}.
 */
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(
        String secret,
        String issuer,
        Duration expiration
) {
    private static final int MIN_HS256_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("app.security.jwt.secret (JWT_SECRET) must be configured and non-blank");
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < MIN_HS256_SECRET_BYTES) {
            throw new IllegalStateException(
                    "app.security.jwt.secret (JWT_SECRET) must be at least 32 UTF-8 bytes (256 bits) for HS256"
            );
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalStateException("app.security.jwt.issuer must be configured and non-blank");
        }
        if (expiration == null || expiration.isZero() || expiration.isNegative()) {
            throw new IllegalStateException("app.security.jwt.expiration must be a positive duration");
        }
    }
}
