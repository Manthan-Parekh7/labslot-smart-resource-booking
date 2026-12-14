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
    private static final Instant BEFORE_START = Instant.parse("2027-04-01T09:59:00Z");

    @Test
    void supportsOnlyConfirmedAndCancelledStatuses() {
        assertThat(BookingStatus.values())
                .containsExactlyInAnyOrder(BookingStatus.CONFIRMED, BookingStatus.CANCELLED);
    }

    @Test
    void defaultConstructorCreatesConfirmedBooking() {
        Booking booking = new Booking(requester(), resource(), START, END);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getCancelledAt()).isNull();
    }

    @Test
    void cancelsConfirmedBookingBeforeStartTimeAndRejectsRepeatedOrExpiredCancellation() {
        Booking booking = new Booking(requester(), resource(), START, END);

        booking.cancel(BEFORE_START);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getCancelledAt()).isEqualTo(BEFORE_START);

        assertThatThrownBy(() -> booking.cancel(BEFORE_START))
                .isInstanceOf(BookingAlreadyCancelledException.class);

        Booking atStart = new Booking(requester(), resource(), START, END);
        assertThatThrownBy(() -> atStart.cancel(START))
                .isInstanceOf(BookingCancellationWindowExpiredException.class);
    }

    private User requester() {
        return new User("Student", "student@example.edu", "hash", UserRole.STUDENT);
    }

    private Resource resource() {
        return new Resource("Optics Lab", ResourceCategory.LAB, "Bench", ResourceStatus.ACTIVE);
    }
}
