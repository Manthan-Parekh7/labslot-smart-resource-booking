package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class BookingRequestFingerprintTest {

    private static final Instant START = Instant.parse("2026-12-15T10:00:00Z");
    private static final Instant END = Instant.parse("2026-12-15T11:00:00Z");

    @Test
    void producesIdenticalFingerprintForIdenticalInputs() {
        String first = BookingRequestFingerprint.generate(15L, START, END);
        String second = BookingRequestFingerprint.generate(15L, START, END);

        assertThat(first).isEqualTo(second);
    }

    @Test
    void produces64CharacterLowercaseHexDigest() {
        String hash = BookingRequestFingerprint.generate(15L, START, END);

        assertThat(hash).matches("^[0-9a-f]{64}$");
    }

    @Test
    void producesSameFingerprintForEquivalentInstantsWithDifferentRepresentations() {
        Instant fromOffset = OffsetDateTime.parse("2026-12-15T15:30:00+05:30").toInstant();
        Instant withMillis = Instant.parse("2026-12-15T10:00:00.000Z");

        String baseHash = BookingRequestFingerprint.generate(15L, START, END);
        String offsetHash = BookingRequestFingerprint.generate(15L, fromOffset, END);
        String millisHash = BookingRequestFingerprint.generate(15L, withMillis, END);

        assertThat(offsetHash).isEqualTo(baseHash);
        assertThat(millisHash).isEqualTo(baseHash);
    }

    @Test
    void changesFingerprintWhenResourceIdChanges() {
        String hash1 = BookingRequestFingerprint.generate(15L, START, END);
        String hash2 = BookingRequestFingerprint.generate(16L, START, END);

        assertThat(hash1).isNotEqualTo(hash2);
    }

    @Test
    void changesFingerprintWhenStartTimeChanges() {
        String hash1 = BookingRequestFingerprint.generate(15L, START, END);
        String hash2 = BookingRequestFingerprint.generate(15L, START.plusSeconds(60), END);

        assertThat(hash1).isNotEqualTo(hash2);
    }

    @Test
    void changesFingerprintWhenEndTimeChanges() {
        String hash1 = BookingRequestFingerprint.generate(15L, START, END);
        String hash2 = BookingRequestFingerprint.generate(15L, START, END.plusSeconds(60));

        assertThat(hash1).isNotEqualTo(hash2);
    }

    @Test
    void rejectsNullResourceId() {
        assertThatThrownBy(() -> BookingRequestFingerprint.generate(null, START, END))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("resourceId");
    }

    @Test
    void rejectsNullTimestamps() {
        assertThatThrownBy(() -> BookingRequestFingerprint.generate(15L, null, END))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("startTime");

        assertThatThrownBy(() -> BookingRequestFingerprint.generate(15L, START, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("endTime");
    }

    @Test
    void rejectsEqualOrReversedTimeIntervals() {
        assertThatThrownBy(() -> BookingRequestFingerprint.generate(15L, START, START))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("startTime");

        assertThatThrownBy(() -> BookingRequestFingerprint.generate(15L, END, START))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("startTime");
    }
}
