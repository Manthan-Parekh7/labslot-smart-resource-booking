-- ==========================================
-- V4: ADMIN-APPROVED BOOKING WORKFLOW
-- ==========================================

-- 1. Expand allowed booking statuses to include PENDING and REJECTED
ALTER TABLE bookings
    DROP CONSTRAINT chk_booking_status;

ALTER TABLE bookings
    ADD CONSTRAINT chk_booking_status
    CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED', 'CANCELLED'));

-- 2. Update exclusion constraint so both PENDING and CONFIRMED reserve time slots
ALTER TABLE bookings
    DROP CONSTRAINT no_overlapping_bookings;

ALTER TABLE bookings
    ADD CONSTRAINT no_overlapping_bookings
    EXCLUDE USING gist (
        resource_id WITH =,
        tstzrange(start_time, end_time, '[)') WITH &&
    )
    WHERE (status IN ('PENDING', 'CONFIRMED'));

-- 3. Add administrator review metadata columns
ALTER TABLE bookings
    ADD COLUMN reviewed_by BIGINT,
    ADD COLUMN reviewed_at TIMESTAMPTZ,
    ADD COLUMN rejection_reason TEXT;

ALTER TABLE bookings
    ADD CONSTRAINT fk_booking_reviewed_by
    FOREIGN KEY (reviewed_by)
    REFERENCES users(id)
    ON DELETE RESTRICT;

ALTER TABLE bookings
    ADD CONSTRAINT chk_booking_review_pair
    CHECK (
        (reviewed_by IS NULL AND reviewed_at IS NULL)
        OR (reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL)
    );

ALTER TABLE bookings
    ADD CONSTRAINT chk_booking_rejection_reason_status
    CHECK (
        rejection_reason IS NULL
        OR (status = 'REJECTED' AND btrim(rejection_reason) <> '')
    );
