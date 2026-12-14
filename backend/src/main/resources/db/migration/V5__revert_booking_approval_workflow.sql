-- ==========================================
-- V5: REVERT UNUSED ADMIN APPROVAL WORKFLOW
-- ==========================================

-- 1. Precondition checks: fail clearly rather than discarding or altering data
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM bookings
        WHERE status IN ('PENDING', 'REJECTED')
    ) THEN
        RAISE EXCEPTION 'Cannot revert booking approval workflow: bookings table contains PENDING or REJECTED rows';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM bookings
        WHERE reviewed_by IS NOT NULL
           OR reviewed_at IS NOT NULL
           OR rejection_reason IS NOT NULL
    ) THEN
        RAISE EXCEPTION 'Cannot revert booking approval workflow: bookings table contains non-null review metadata';
    END IF;
END $$;

-- 2. Remove approval-specific constraints and columns
ALTER TABLE bookings
    DROP CONSTRAINT chk_booking_rejection_reason_status,
    DROP CONSTRAINT chk_booking_review_pair,
    DROP CONSTRAINT fk_booking_reviewed_by;

ALTER TABLE bookings
    DROP COLUMN reviewed_by,
    DROP COLUMN reviewed_at,
    DROP COLUMN rejection_reason;

-- 3. Restore exclusion constraint so only CONFIRMED bookings reserve intervals
ALTER TABLE bookings
    DROP CONSTRAINT no_overlapping_bookings;

ALTER TABLE bookings
    ADD CONSTRAINT no_overlapping_bookings
    EXCLUDE USING gist (
        resource_id WITH =,
        tstzrange(start_time, end_time, '[)') WITH &&
    )
    WHERE (status = 'CONFIRMED');

-- 4. Restore booking status CHECK constraint to CONFIRMED and CANCELLED
ALTER TABLE bookings
    DROP CONSTRAINT chk_booking_status;

ALTER TABLE bookings
    ADD CONSTRAINT chk_booking_status
    CHECK (status IN ('CONFIRMED', 'CANCELLED'));
