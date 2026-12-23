package com.roomscanner.pp.booking.domain;

/** Who moved a booking to a new status (data model {@code BookingStatusHistory.actor}). */
public enum ActorType {
    /** Through the Customer Portal: booking (PP-OP-06) and customer cancellation (PP-OP-09). */
    CUSTOMER,
    /** Through the PP frontend: approval and receptionist cancellation. */
    RECEPTIONIST,
    /** PP itself, e.g. completing a stay after checkout (#289). */
    SYSTEM
}
