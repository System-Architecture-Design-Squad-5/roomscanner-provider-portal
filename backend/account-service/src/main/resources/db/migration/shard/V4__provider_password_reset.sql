CREATE TABLE provider_password_reset (
    token_hash CHAR(64) PRIMARY KEY,
    provider_id UUID NOT NULL REFERENCES provider_account (provider_id) ON DELETE CASCADE,
    issued_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL CHECK (expires_at > issued_at),
    used_at TIMESTAMPTZ CHECK (used_at >= issued_at)
);

CREATE INDEX provider_password_reset_provider_issued_idx
    ON provider_password_reset (provider_id, issued_at DESC);
