-- Add the ERD's category field once its initial value and nullability are agreed.
-- Category is not an input to local registration (PP-REG-S01).
CREATE TABLE provider_account (
    provider_id UUID PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    phone VARCHAR(16) NOT NULL UNIQUE,
    country_of_residence CHAR(2) NOT NULL,
    company_name VARCHAR(150) NOT NULL,
    address VARCHAR(255) NOT NULL,
    logo_url VARCHAR(500),
    password_hash VARCHAR(255),
    google_subject VARCHAR(255) UNIQUE,
    activated BOOLEAN NOT NULL DEFAULT FALSE,
    paypal_merchant_id VARCHAR(64),
    stripe_account_id VARCHAR(64)
);

CREATE TABLE provider_activation_token (
    token_hash CHAR(64) PRIMARY KEY,
    provider_id UUID NOT NULL REFERENCES provider_account (provider_id),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ
);
