-- Across both country shards (data model: PaymentBinding, CustomerBookingIndex, global). Written in the same
-- transaction as the booking: the shard connection reaches these tables as global.*.

-- Each CP order, gateway payment and charge can be bound to one quote only (PP-03 step 4, D-14).
-- binding_value: ORDER = "<source>:<orderId>", PAYMENT / CHARGE = "<gateway>:<reference>".
CREATE TABLE payment_binding (
    binding_type   varchar(10)   NOT NULL CHECK (binding_type IN ('ORDER', 'PAYMENT', 'CHARGE')),
    binding_value  varchar(160)  NOT NULL,
    quote_id       uuid          NOT NULL,
    country        char(2)       NOT NULL CHECK (country IN ('VN', 'SG')),
    created_at     timestamptz   NOT NULL,
    PRIMARY KEY (binding_type, binding_value)
);
CREATE INDEX idx_payment_binding_quote ON payment_binding (quote_id);

-- Which shard holds each of a customer's bookings, so listing them (PP-OP-08) reads only those shards.
-- customer_id is CP's user ID (a string, as on quote.customer_id).
CREATE TABLE customer_booking_index (
    customer_id  varchar(120)  NOT NULL,
    booking_id   uuid          NOT NULL,
    country      char(2)       NOT NULL CHECK (country IN ('VN', 'SG')),
    PRIMARY KEY (customer_id, booking_id)
);
