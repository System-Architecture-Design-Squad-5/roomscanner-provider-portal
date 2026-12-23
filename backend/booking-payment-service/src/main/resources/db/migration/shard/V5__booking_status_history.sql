-- Every status a booking has had (data model: BookingStatusHistory; #203). A cancellation's CancellationInfo
-- (cancelledBy, reason, cancelledAt) is its CANCELLED row.

CREATE TABLE booking_status_history (
    history_id   uuid          PRIMARY KEY,
    booking_id   uuid          NOT NULL REFERENCES booking (booking_id),
    to_status    varchar(20)   NOT NULL CHECK (to_status IN ('PENDING_APPROVAL', 'CONFIRMED', 'CANCELLED',
                                                             'COMPLETED')),
    actor        varchar(20)   NOT NULL CHECK (actor IN ('CUSTOMER', 'RECEPTIONIST', 'SYSTEM')),
    reason       varchar(500),
    changed_at   timestamptz   NOT NULL
);
CREATE INDEX idx_booking_status_history_booking ON booking_status_history (booking_id, changed_at);
