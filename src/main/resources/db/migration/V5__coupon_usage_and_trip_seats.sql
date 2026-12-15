-- AUDIT-DB-04: coupon usage is counted atomically; trip seats are protected by optimistic locking.
-- coupon_counted marks rentals whose coupon use was counted (rentals created before V5 were not),
-- so voiding an old rental never gives back a use it never took.
ALTER TABLE rentals ADD COLUMN IF NOT EXISTS coupon_counted BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE coupons SET used_count = 0 WHERE used_count IS NULL;
ALTER TABLE coupons ALTER COLUMN used_count SET DEFAULT 0;
ALTER TABLE coupons ALTER COLUMN used_count SET NOT NULL;

ALTER TABLE trip_posts ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE trip_posts ADD CONSTRAINT ck_trip_posts_available_seats CHECK (available_seats >= 0) NOT VALID;
