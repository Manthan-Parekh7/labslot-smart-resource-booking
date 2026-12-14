package com.labslot.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.labslot.backend.resource.Resource;
import com.labslot.backend.resource.ResourceCategory;
import com.labslot.backend.resource.ResourceStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserRole;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class BookingDomainTest {

    private static final Instant START = Instant.parse("2027-04-01T10:00:00Z");
    private static final Instant END = Instant.parse("2027-04-01T12:00:00Z");
    private static final Instant REVIEWED_AT = Instant.parse("2027-03-31T15:30:00Z");
    private static final Instant CANCELLED_AT = Instant.parse("2027-04-01T09:00:00Z");

    @Test
    void defaultConstructorCreatesConfirmedBookingWithNullReviewMetadata() {
        Booking booking = new Booking(requester(), resource(), START, END);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getReviewedBy()).isNull();
        assertThat(booking.getReviewedAt()).isNull();
        assertThat(booking.getRejectionReason()).isNull();
    }

    @Test
    void approvesPendingBookingAndRecordsReviewerAndTimestamp() {
        User admin = admin();
        Booking booking = new Booking(requester(), resource(), START, END, BookingStatus.PENDING);

        booking.approve(admin, REVIEWED_AT);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getReviewedBy()).isSameAs(admin);
        assertThat(booking.getReviewedAt()).isEqualTo(REVIEWED_AT);
        assertThat(booking.getRejectionReason()).isNull();
    }

    @Test
    void rejectsPendingBookingWithTrimmedReasonAndNormalizesBlankOrNullReason() {
        User admin = admin();

        Booking withReason = new Booking(requester(), resource(), START, END, BookingStatus.PENDING);
        withReason.reject(admin, REVIEWED_AT, "  Scheduled calibration  ");
        assertThat(withReason.getStatus()).isEqualTo(BookingStatus.REJECTED);
        assertThat(withReason.getReviewedBy()).isSameAs(admin);
        assertThat(withReason.getReviewedAt()).isEqualTo(REVIEWED_AT);
        assertThat(withReason.getRejectionReason()).isEqualTo("Scheduled calibration");

        Booking withBlankReason = new Booking(requester(), resource(), START, END, BookingStatus.PENDING);
        withBlankReason.reject(admin, REVIEWED_AT, "   \t\n  ");
        assertThat(withBlankReason.getStatus()).isEqualTo(BookingStatus.REJECTED);
        assertThat(withBlankReason.getRejectionReason()).isNull();

        Booking withNullReason = new Booking(requester(), resource(), START, END, BookingStatus.PENDING);
        withNullReason.reject(admin, REVIEWED_AT, null);
        assertThat(withNullReason.getStatus()).isEqualTo(BookingStatus.REJECTED);
        assertThat(withNullReason.getRejectionReason()).isNull();
    }

    @Test
    void rejectsInvalidStateTransitionsForApproveAndReject() {
        User admin = admin();

        Booking confirmed = new Booking(requester(), resource(), START, END, BookingStatus.CONFIRMED);
        assertThatThrownBy(() -> confirmed.approve(admin, REVIEWED_AT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PENDING");
        assertThatThrownBy(() -> confirmed.reject(admin, REVIEWED_AT, "No longer needed"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PENDING");

        Booking rejected = new Booking(requester(), resource(), START, END, BookingStatus.PENDING);
        rejected.reject(admin, REVIEWED_AT, "Conflict");
        assertThatThrownBy(() -> rejected.approve(admin, REVIEWED_AT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PENDING");
        assertThatThrownBy(() -> rejected.reject(admin, REVIEWED_AT, "Again"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PENDING");

        Booking cancelled = new Booking(requester(), resource(), START, END, BookingStatus.CONFIRMED);
        cancelled.cancel(CANCELLED_AT);
        assertThatThrownBy(() -> cancelled.approve(admin, REVIEWED_AT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PENDING");
        assertThatThrownBy(() -> cancelled.reject(admin, REVIEWED_AT, "Cancelled"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PENDING");
    }

    @Test
    void rejectsNullAdministratorOrReviewTimestamp() {
        User admin = admin();
        Booking pending = new Booking(requester(), resource(), START, END, BookingStatus.PENDING);

        assertThatThrownBy(() -> pending.approve(null, REVIEWED_AT))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("administrator");
        assertThatThrownBy(() -> pending.approve(admin, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("reviewedAt");

        assertThatThrownBy(() -> pending.reject(null, REVIEWED_AT, "Reason"))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("administrator");
        assertThatThrownBy(() -> pending.reject(admin, null, "Reason"))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("reviewedAt");
    }

    private User requester() {
        return new User("Student", "student@example.edu", "hash", UserRole.STUDENT);
    }

    private User admin() {
        return new User("Admin", "admin@example.edu", "hash", UserRole.ADMIN);
    }

    private Resource resource() {
        return new Resource("Optics Lab", ResourceCategory.LAB, "Bench", ResourceStatus.ACTIVE);
    }
}
