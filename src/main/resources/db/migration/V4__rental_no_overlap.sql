-- AUDIT-DBK-01..04: the database is the source of truth against double booking.
-- A rental blocks [start_time, end_time + buffer_minutes) of its vehicle while it holds a slot,
-- which is exactly the overlap rule enforced by RentalServiceImpl (same vehicle => same buffer).
CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE rentals ADD COLUMN IF NOT EXISTS buffer_minutes INTEGER NOT NULL DEFAULT 0;
ALTER TABLE rentals ADD COLUMN IF NOT EXISTS awaiting_payment_since TIMESTAMP(6);

UPDATE rentals r
SET buffer_minutes = CASE WHEN v.vehicle_type = 'CAR' THEN 120 ELSE 30 END
FROM vehicles v
WHERE v.id = r.vehicle_id;

UPDATE rentals SET awaiting_payment_since = updated_at
WHERE status = 'AWAITING_PAYMENT' AND awaiting_payment_since IS NULL;

-- New rows must have a positive duration (existing rows are not re-checked).
ALTER TABLE rentals ADD CONSTRAINT ck_rentals_time_order CHECK (end_time > start_time) NOT VALID;

DO $$
DECLARE
    bad_order INTEGER;
    overlap_pairs INTEGER;
BEGIN
    SELECT COUNT(*) INTO bad_order FROM rentals
    WHERE status IN ('PENDING_APPROVAL', 'AWAITING_PAYMENT', 'APPROVED', 'ACTIVE')
      AND end_time <= start_time;
    IF bad_order > 0 THEN
        RAISE EXCEPTION 'V4 aborted: % slot-holding rentals have end_time <= start_time; fix or cancel them first', bad_order;
    END IF;

    SELECT COUNT(*) INTO overlap_pairs
    FROM rentals a
    JOIN rentals b ON a.vehicle_id = b.vehicle_id AND a.id < b.id
    WHERE a.status IN ('PENDING_APPROVAL', 'AWAITING_PAYMENT', 'APPROVED', 'ACTIVE')
      AND b.status IN ('PENDING_APPROVAL', 'AWAITING_PAYMENT', 'APPROVED', 'ACTIVE')
      AND tsrange(a.start_time, a.end_time + a.buffer_minutes * INTERVAL '1 minute', '[)')
       && tsrange(b.start_time, b.end_time + b.buffer_minutes * INTERVAL '1 minute', '[)');
    IF overlap_pairs > 0 THEN
        RAISE EXCEPTION 'V4 aborted: % pairs of slot-holding rentals overlap; resolve them manually before migrating', overlap_pairs;
    END IF;
END $$;

ALTER TABLE rentals ADD CONSTRAINT ex_rentals_no_overlap EXCLUDE USING gist (
    vehicle_id WITH =,
    tsrange(start_time, end_time + buffer_minutes * INTERVAL '1 minute', '[)') WITH &&
) WHERE (status IN ('PENDING_APPROVAL', 'AWAITING_PAYMENT', 'APPROVED', 'ACTIVE'));
