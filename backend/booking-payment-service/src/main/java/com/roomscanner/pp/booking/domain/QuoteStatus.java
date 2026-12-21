package com.roomscanner.pp.booking.domain;

/**
 * Where a quote's hold is. Only {@link #ACTIVE} counts in {@code RoomNightInventory.heldQuantity}; leaving
 * {@code ACTIVE} releases the hold or turns it into a booking, and happens once.
 */
public enum QuoteStatus {
    /** Holding rooms until {@code holdExpiresAt}. */
    ACTIVE,
    /** The same customer quoted the same room again; this hold was released (PP-OP-05). */
    REPLACED,
    /** Not booked within 15 minutes; the hold was released (HoldExpiryWatcher). */
    EXPIRED,
    /** A booking was created from it (#202). Its rooms are now reserved, not held. */
    CONSUMED,
    /** The booking was rejected after payment and compensation was authorized (D-14, #244). */
    REJECTED_COMPENSATION_AUTHORIZED
}
