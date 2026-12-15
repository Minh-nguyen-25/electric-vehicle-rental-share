-- Rollback script for V4__rental_no_overlap.sql
ALTER TABLE rentals DROP CONSTRAINT IF EXISTS ex_rentals_no_overlap;
ALTER TABLE rentals DROP CONSTRAINT IF EXISTS ck_rentals_time_order;
ALTER TABLE rentals DROP COLUMN IF EXISTS awaiting_payment_since;
ALTER TABLE rentals DROP COLUMN IF EXISTS buffer_minutes;
-- btree_gist is left installed (harmless, may be used elsewhere).
