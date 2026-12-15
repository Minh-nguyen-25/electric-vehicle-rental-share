-- Rollback script for V3__vehicle_device_key.sql
ALTER TABLE vehicles DROP COLUMN IF EXISTS device_key_hash;
