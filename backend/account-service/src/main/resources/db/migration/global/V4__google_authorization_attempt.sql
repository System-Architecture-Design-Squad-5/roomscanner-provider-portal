CREATE TABLE provider_google_authorization_attempt (
    state_digest CHAR(64) PRIMARY KEY,
    browser_digest CHAR(64) NOT NULL,
    nonce VARCHAR(43) NOT NULL,
    pkce_verifier VARCHAR(43) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX provider_google_authorization_attempt_expiry_idx
    ON provider_google_authorization_attempt (expires_at);
