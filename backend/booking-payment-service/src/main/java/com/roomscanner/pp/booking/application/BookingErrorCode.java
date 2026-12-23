package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.common.error.ErrorCode;

/** booking's operation-specific error codes (api-contract PP-02, PP-03). The shared ones are in CommonErrorCode. */
public enum BookingErrorCode implements ErrorCode {

    /** Fewer rooms free than requested on some night of the stay (D-05). The error has {@code availableQuantity}. */
    INSUFFICIENT_AVAILABILITY(409),
    /** More rooms than guests: {@code quantity > adults + children} (PP-BOOK-S02). */
    BOOKING_QUANTITY_EXCEEDS_GUESTS(422),
    /** More guests than the rooms hold: {@code adults + children > quantity × maxOccupancy}. */
    OCCUPANCY_EXCEEDED(422),
    /** The quote's hold is no longer active (expired or replaced). */
    QUOTE_EXPIRED(409),
    /** The booking doesn't match its quote (customer, room, dates, guests or payment mode), or there is no such quote. */
    QUOTE_MISMATCH(409),
    /** The quote already has a different booking. */
    QUOTE_ALREADY_CONSUMED(409),
    /** The CP order already paid for another quote. */
    ORDER_ALREADY_BOUND(409),
    /** The gateway payment or charge already paid for another quote. */
    PAYMENT_ALREADY_BOUND(409),
    /** The payment amount or currency isn't the quote's total. */
    PAYMENT_AMOUNT_MISMATCH(422),
    /** Too late to cancel (D-08): the customer from check-in day, the receptionist from checkout day. */
    CANCELLATION_WINDOW_CLOSED(409);

    private final int httpStatus;

    BookingErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
