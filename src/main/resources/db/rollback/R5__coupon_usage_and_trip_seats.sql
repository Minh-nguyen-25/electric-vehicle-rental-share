-- Rollback script for V5__coupon_usage_and_trip_seats.sql
ALTER TABLE trip_posts DROP CONSTRAINT IF EXISTS ck_trip_posts_available_seats;
ALTER TABLE trip_posts DROP COLUMN IF EXISTS version;
ALTER TABLE coupons ALTER COLUMN used_count DROP NOT NULL;
ALTER TABLE coupons ALTER COLUMN used_count DROP DEFAULT;
ALTER TABLE rentals DROP COLUMN IF EXISTS coupon_counted;
