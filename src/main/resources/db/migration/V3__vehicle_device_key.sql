-- AUDIT-WS-03: per-vehicle GPS device key. Only the SHA-256 hash is stored.
ALTER TABLE vehicles ADD COLUMN IF NOT EXISTS device_key_hash VARCHAR(64);
