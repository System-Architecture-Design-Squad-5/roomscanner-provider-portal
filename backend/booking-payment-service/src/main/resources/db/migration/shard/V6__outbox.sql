-- Transactional outbox (data model OutboxEvent; PP-04 "Publishing"; #266). A booking change and its events are
-- written in the same transaction, so a rolled-back change has no event and a committed one is never lost; the
-- relay publishes the rows in id order and marks each one after Kafka acknowledges it.

CREATE TABLE outbox_event (
    id            bigserial     PRIMARY KEY,               -- publishing order
    event_id      uuid          NOT NULL UNIQUE,           -- the payload's eventId: CP de-duplicates on it
    topic         varchar(80)   NOT NULL,
    message_key   varchar(80)   NOT NULL,                  -- bookingId: one partition per booking, in order
    event_type    varchar(40)   NOT NULL,
    booking_id    uuid          NOT NULL REFERENCES booking (booking_id),
    sequence      int           NOT NULL CHECK (sequence >= 1),  -- per booking, one number per change (PP-04)
    envelope      text          NOT NULL,                  -- the exact message, so a resend is identical
    created_at    timestamptz   NOT NULL,
    published_at  timestamptz,
    attempts      int           NOT NULL DEFAULT 0,
    last_error    varchar(500),
    UNIQUE (booking_id, topic, sequence)
);
-- What the relay reads: unpublished rows, oldest first.
CREATE INDEX idx_outbox_unpublished ON outbox_event (id) WHERE published_at IS NULL;
CREATE INDEX idx_outbox_booking ON outbox_event (booking_id, event_type);

-- The Stripe transfer of an escrow release (data model Payment.releaseReference; filled by #207).
ALTER TABLE payment ADD COLUMN release_reference varchar(120);
