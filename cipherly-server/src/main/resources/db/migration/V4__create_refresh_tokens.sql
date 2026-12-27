-- One row per refresh token ever issued. Only a SHA-256 hash is stored, never the token itself,
-- so a leaked database can't be used to log in. Rows are revoked, not deleted, which is how a
-- reused (stolen) token is recognised.
CREATE TABLE refresh_tokens (
    id          UUID                        NOT NULL PRIMARY KEY,
    user_id     UUID                        NOT NULL REFERENCES users (id),
    token_hash  VARCHAR(64)                 NOT NULL,
    created_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    expires_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    revoked_at  TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id);
