CREATE TABLE provider_google_identity (
    google_subject VARCHAR(255) PRIMARY KEY,
    provider_id UUID NOT NULL UNIQUE,
    shard_no SMALLINT NOT NULL CHECK (shard_no IN (0, 1))
);

CREATE TABLE provider_google_onboarding (
    ticket_digest CHAR(64) PRIMARY KEY,
    google_subject VARCHAR(255) NOT NULL,
    verified_email VARCHAR(254) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX provider_google_onboarding_expiry_idx ON provider_google_onboarding (expires_at);
