package com.labslot.backend.booking;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Generates deterministic SHA-256 fingerprints for booking creation requests.
 *
 * <p>Uses the versioned canonical format:
 * {@code booking:v1|resourceId=<id>|startTime=<utc-iso8601>|endTime=<utc-iso8601>}.
 * Versioning the format ensures that if future booking request versions introduce additional
 * semantic fields, their hashes remain distinct from {@code v1} requests.
 */
public final class BookingRequestFingerprint {

    private static final String FORMAT_PREFIX = "booking:v1";
    private static final HexFormat HEX_FORMAT = HexFormat.of();

    private BookingRequestFingerprint() {
    }

    /**
     * Computes a 64-character lowercase hexadecimal SHA-256 fingerprint from the semantic
     * booking request fields.
     *
     * @param resourceId target resource identifier (non-null)
     * @param startTime booking start instant (non-null, strictly before {@code endTime})
     * @param endTime booking end instant (non-null)
     * @return 64-character lowercase hex SHA-256 digest
     */
    public static String generate(Long resourceId, Instant startTime, Instant endTime) {
        if (resourceId == null) {
            throw new IllegalArgumentException("resourceId must not be null");
        }
        if (startTime == null || endTime == null) {
            throw new IllegalArgumentException("startTime and endTime must not be null");
        }
        if (!startTime.isBefore(endTime)) {
            throw new IllegalArgumentException("startTime must be before endTime");
        }

        String canonical = FORMAT_PREFIX
                + "|resourceId=" + resourceId
                + "|startTime=" + startTime
                + "|endTime=" + endTime;

        return sha256Hex(canonical);
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HEX_FORMAT.formatHex(hashBytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is not available", ex);
        }
    }
}
