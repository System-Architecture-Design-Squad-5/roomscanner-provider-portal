package com.roomscanner.pp.common.types;

/** Booking status (api-contract {@code 02-shared-types.md}). PP is authoritative; PENDING_APPROVAL never expires. */
public enum BookingStatus {
    /** Created and paid, waiting for the receptionist. Rooms reserved; no automatic expiry (PP-BOOK-S02). */
    PENDING_APPROVAL,
    /** Approved by the receptionist. Rooms reserved. */
    CONFIRMED,
    /** Cancelled by the customer or the receptionist. Rooms released. */
    CANCELLED,
    /** The check-out date of a confirmed booking has passed. */
    COMPLETED
}
