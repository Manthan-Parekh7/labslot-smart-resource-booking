package com.labslot.backend.booking;

import com.labslot.backend.resource.Resource;
import com.labslot.backend.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

/**
 * JPA entity mapping the {@code bookings} table defined in V2 Flyway migration.
 */
@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resource_id", nullable = false)
    private Resource resource;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    protected Booking() {
    }

    public Booking(User user, Resource resource, Instant startTime, Instant endTime) {
        this(user, resource, startTime, endTime, BookingStatus.CONFIRMED);
    }

    public Booking(
            User user,
            Resource resource,
            Instant startTime,
            Instant endTime,
            BookingStatus status
    ) {
        this.user = Objects.requireNonNull(user, "user must not be null");
        this.resource = Objects.requireNonNull(resource, "resource must not be null");
        this.startTime = Objects.requireNonNull(startTime, "startTime must not be null");
        this.endTime = Objects.requireNonNull(endTime, "endTime must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    /**
     * Transitions this booking from {@link BookingStatus#CONFIRMED} to {@link BookingStatus#CANCELLED}
     * if {@code cancelledAt} is strictly before {@code startTime}.
     */
    public void cancel(Instant cancelledAt) {
        Objects.requireNonNull(cancelledAt, "cancelledAt must not be null");
        if (this.status == BookingStatus.CANCELLED) {
            throw new BookingAlreadyCancelledException(this.id);
        }
        if (!cancelledAt.isBefore(this.startTime)) {
            throw new BookingCancellationWindowExpiredException(this.id, this.startTime);
        }
        this.status = BookingStatus.CANCELLED;
        this.cancelledAt = cancelledAt;
    }

    /**
     * Approves a {@link BookingStatus#PENDING} booking, transitioning it to
     * {@link BookingStatus#CONFIRMED} and recording the reviewing administrator and timestamp.
     */
    public void approve(User administrator, Instant reviewedAt) {
        Objects.requireNonNull(administrator, "administrator must not be null");
        Objects.requireNonNull(reviewedAt, "reviewedAt must not be null");
        if (this.status != BookingStatus.PENDING) {
            throw new IllegalStateException(
                    "Only PENDING bookings can be approved (current status: " + this.status + ")"
            );
        }
        this.status = BookingStatus.CONFIRMED;
        this.reviewedBy = administrator;
        this.reviewedAt = reviewedAt;
        this.rejectionReason = null;
    }

    /**
     * Rejects a {@link BookingStatus#PENDING} booking, transitioning it to
     * {@link BookingStatus#REJECTED} and recording the reviewing administrator, timestamp,
     * and optional normalized rejection reason.
     */
    public void reject(User administrator, Instant reviewedAt, String rejectionReason) {
        Objects.requireNonNull(administrator, "administrator must not be null");
        Objects.requireNonNull(reviewedAt, "reviewedAt must not be null");
        if (this.status != BookingStatus.PENDING) {
            throw new IllegalStateException(
                    "Only PENDING bookings can be rejected (current status: " + this.status + ")"
            );
        }
        this.status = BookingStatus.REJECTED;
        this.reviewedBy = administrator;
        this.reviewedAt = reviewedAt;
        this.rejectionReason = normalizeRejectionReason(rejectionReason);
    }

    private static String normalizeRejectionReason(String rejectionReason) {
        if (rejectionReason == null) {
            return null;
        }
        String trimmed = rejectionReason.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Resource getResource() {
        return resource;
    }

    public Instant getStartTime() {
        return startTime;
    }

    public Instant getEndTime() {
        return endTime;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public User getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }
}
