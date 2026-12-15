-- Rollback script for V6__token_version_and_refresh_tokens.sql
DROP TABLE IF EXISTS refresh_tokens;
ALTER TABLE profiles DROP COLUMN IF EXISTS token_version;
