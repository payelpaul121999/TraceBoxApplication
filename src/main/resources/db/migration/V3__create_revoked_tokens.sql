-- Logout / token invalidation strategy: revoked JWT IDs (jti) are stored here
-- until the token's natural expiry, after which rows can be purged.
CREATE TABLE revoked_tokens (
    jti        VARCHAR(64) PRIMARY KEY,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_revoked_tokens_expires_at ON revoked_tokens (expires_at);
