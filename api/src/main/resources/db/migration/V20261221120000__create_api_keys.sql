-- Per-user API keys for read-only machine access (scope directory:read).
-- Only the SHA-256 hash of the key is stored; the plaintext is shown once at creation.
CREATE TABLE api_keys (
    id           UUID PRIMARY KEY,
    user_id      UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name         VARCHAR(100) NOT NULL,
    key_prefix   VARCHAR(8)   NOT NULL,
    key_hash     VARCHAR(64)  NOT NULL,
    scopes       TEXT[]       NOT NULL,
    expires_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    last_used_at TIMESTAMP WITH TIME ZONE,
    revoked_at   TIMESTAMP WITH TIME ZONE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_api_keys_key_hash UNIQUE (key_hash)
);

CREATE INDEX idx_api_keys_user_id ON api_keys(user_id);

-- Directory sync reads: scoped by user, ordered by updated_at, id.
CREATE INDEX idx_persons_user_updated_at ON persons(user_id, updated_at, id);
