-- Bookings and their payments (data model: Booking, Payment; PP-OP-06). A booking is created from exactly one
-- quote, in the quote's country shard, in the same transaction that turns the quote's hold into reserved rooms.

CREATE TABLE booking (
    booking_id              uuid          PRIMARY KEY,
    booking_code            varchar(16)   NOT NULL UNIQUE,
    quote_id                uuid          NOT NULL UNIQUE REFERENCES quote (quote_id),  -- one booking per quote
    country                 char(2)       NOT NULL CHECK (country IN ('VN', 'SG')),
    status                  varchar(20)   NOT NULL CHECK (status IN ('PENDING_APPROVAL', 'CONFIRMED', 'CANCELLED',
                                                                     'COMPLETED')),
    customer_email          varchar(254)  NOT NULL,
    customer_phone          varchar(16)   NOT NULL,
    customer_country        char(2)       NOT NULL,
    -- Membership as CP sent it with the booking (CP-BOOK-S01). Not in the T30 diagram: added so the booking keeps
    -- the membership it was created with; the quote keeps the one it was priced with.
    membership_tier         varchar(10)   NOT NULL CHECK (membership_tier IN ('STANDARD', 'PREMIUM')),
    membership_status       varchar(10)   NOT NULL CHECK (membership_status IN ('ACTIVE', 'EXPIRED', 'NONE')),
    membership_valid_until  timestamptz,
    special_request         varchar(500),
    archived_from_workflow  boolean       NOT NULL DEFAULT false,
    created_at              timestamptz   NOT NULL,
    updated_at              timestamptz   NOT NULL
);
-- The receptionist's workflow lists, newest first (#198).
CREATE INDEX idx_booking_status_created ON booking (status, created_at DESC);

-- The CP order and gateway payment a booking was paid with. Release, refund and payout columns come with the
-- payment tasks (#206-#208, #244).
CREATE TABLE payment (
    quote_id                uuid          PRIMARY KEY REFERENCES quote (quote_id),
    country                 char(2)       NOT NULL CHECK (country IN ('VN', 'SG')),
    gateway                 varchar(20)   NOT NULL CHECK (gateway IN ('NONE', 'PAYPAL_SANDBOX', 'STRIPE_SANDBOX')),
    order_id                varchar(120)  NOT NULL,
    payment_reference       varchar(120),
    charge_reference        varchar(120),
    amount_minor            bigint        NOT NULL CHECK (amount_minor >= 0),
    paid_at                 timestamptz,
    escrow_status           varchar(20)   CHECK (escrow_status IN ('HELD', 'RELEASE_PENDING', 'RELEASED',
                                                                   'RELEASE_FAILED', 'REFUNDED')),
    return_payment_status   varchar(20)   NOT NULL CHECK (return_payment_status IN ('NOT_REQUIRED', 'PENDING',
                                                                                    'SUCCEEDED', 'FAILED'))
);
