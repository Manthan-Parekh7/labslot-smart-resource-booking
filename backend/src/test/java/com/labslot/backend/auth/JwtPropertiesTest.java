package com.labslot.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.labslot.backend.config.JwtProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class JwtPropertiesTest {

    @Test
    void acceptsValidProperties() {
        JwtProperties properties = new JwtProperties(
                "0123456789abcdef0123456789abcdef",
                "labslot",
                Duration.ofMinutes(15)
        );
        assertThat(properties.issuer()).isEqualTo("labslot");
        assertThat(properties.expiration()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void rejectsMissingOrShortSecret() {
        assertThatThrownBy(() -> new JwtProperties("", "labslot", Duration.ofMinutes(15)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        assertThatThrownBy(() -> new JwtProperties("too-short-secret", "labslot", Duration.ofMinutes(15)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32");
    }

    @Test
    void rejectsInvalidIssuerOrExpiration() {
        assertThatThrownBy(() -> new JwtProperties(
                "0123456789abcdef0123456789abcdef", " ", Duration.ofMinutes(15)
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("issuer");

        assertThatThrownBy(() -> new JwtProperties(
                "0123456789abcdef0123456789abcdef", "labslot", Duration.ZERO
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("expiration");
    }
}
