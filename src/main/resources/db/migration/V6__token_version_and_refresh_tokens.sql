-- P4-3: revocable sessions. token_version is embedded in access tokens; bumping it revokes them all.
ALTER TABLE profiles ADD COLUMN token_version INT NOT NULL DEFAULT 0;

-- Rotating refresh tokens. Only the SHA-256 of the token is stored. Tokens issued from one login form a
-- family; presenting a token that was already rotated revokes the whole family (theft detection).
CREATE TABLE refresh_tokens (
    id           UUID PRIMARY KEY,
    profile_id   UUID         NOT NULL REFERENCES profiles (id) ON DELETE CASCADE,
    family_id    UUID         NOT NULL,
    token_hash   VARCHAR(64)  NOT NULL UNIQUE,
    expires_at   TIMESTAMP(6) NOT NULL,
    created_at   TIMESTAMP(6) NOT NULL,
    rotated_at   TIMESTAMP(6),
    revoked_at   TIMESTAMP(6)
);
CREATE INDEX idx_refresh_tokens_profile ON refresh_tokens (profile_id);
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
