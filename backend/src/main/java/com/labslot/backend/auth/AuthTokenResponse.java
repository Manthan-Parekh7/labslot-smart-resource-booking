package com.labslot.backend.auth;

/**
 * Response returned upon successful authentication.
 */
public record AuthTokenResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        AuthUserResponse user
) {
}
