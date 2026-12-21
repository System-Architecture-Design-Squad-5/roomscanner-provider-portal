-- Quotes and their 15-minute inventory holds (data model: Quote, AppliedDiscount, RoomNightInventory; PP-OP-05,
-- D-05, D-14). Stored in the room's country shard, next to booking's room copies.

-- How many rooms of one room listing are reserved (PENDING_APPROVAL / CONFIRMED bookings) and held (active quotes)
-- on one night. A row is created the first time a stay covers that night.
-- available(night) = room_inventory.total_quantity - reserved_quantity - held_quantity
CREATE TABLE room_night_inventory (
    room_id            uuid     NOT NULL REFERENCES room_inventory (room_id),
    stay_date          date     NOT NULL,
    country            char(2)  NOT NULL CHECK (country IN ('VN', 'SG')),
    reserved_quantity  int      NOT NULL DEFAULT 0 CHECK (reserved_quantity >= 0),
    held_quantity      int      NOT NULL DEFAULT 0 CHECK (held_quantity >= 0),
    PRIMARY KEY (room_id, stay_date)
);

-- A price quote and the hold it places. ACTIVE = the hold counts in room_night_inventory.held_quantity.
-- Every other status has released the hold (REPLACED, EXPIRED) or turned it into a booking (CONSUMED).
CREATE TABLE quote (
    quote_id                    uuid          PRIMARY KEY,
    customer_id                 varchar(120)  NOT NULL,
    source_platform             varchar(32)   NOT NULL,
    room_id                     uuid          NOT NULL REFERENCES room_inventory (room_id),
    country                     char(2)       NOT NULL CHECK (country IN ('VN', 'SG')),
    check_in_date               date          NOT NULL,
    check_out_date              date          NOT NULL,
    quantity                    int           NOT NULL CHECK (quantity >= 1),
    adults                      int           NOT NULL CHECK (adults >= 1),
    children                    int           NOT NULL CHECK (children >= 0),
    payment_mode                varchar(10)   NOT NULL CHECK (payment_mode IN ('SIMULATED', 'DIRECT', 'ESCROW')),
    membership_tier             varchar(10)   NOT NULL CHECK (membership_tier IN ('STANDARD', 'PREMIUM')),
    membership_status           varchar(10)   NOT NULL CHECK (membership_status IN ('ACTIVE', 'EXPIRED', 'NONE')),
    membership_valid_until      timestamptz,
    unit_price_per_night_minor  bigint        NOT NULL CHECK (unit_price_per_night_minor >= 0),
    payee_account_id            varchar(64),
    status                      varchar(40)   NOT NULL CHECK (status IN ('ACTIVE', 'REPLACED', 'EXPIRED', 'CONSUMED',
                                                                         'REJECTED_COMPENSATION_AUTHORIZED')),
    hold_expires_at             timestamptz   NOT NULL,
    created_at                  timestamptz   NOT NULL,
    CHECK (check_out_date > check_in_date)
);

-- One active hold per customer and room (PP-OP-05): a new quote replaces the previous hold.
CREATE UNIQUE INDEX uq_quote_one_active_hold ON quote (source_platform, customer_id, room_id) WHERE status = 'ACTIVE';
-- The expiry sweeper's query.
CREATE INDEX idx_quote_active_expiry ON quote (hold_expires_at) WHERE status = 'ACTIVE';

-- The Premium discount a quote applied, kept as it was at quote time (D-06): a later policy change doesn't move it.
CREATE TABLE applied_discount (
    quote_id             uuid          PRIMARY KEY REFERENCES quote (quote_id),
    discount_package_id  uuid          NOT NULL,
    name                 varchar(100)  NOT NULL,
    type                 varchar(20)   NOT NULL CHECK (type IN ('PERCENTAGE', 'FIXED_PER_NIGHT')),
    value                int           NOT NULL CHECK (value >= 1),
    amount_minor         bigint        NOT NULL CHECK (amount_minor >= 0)
);
