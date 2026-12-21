package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.common.error.ErrorCode;

/** booking's operation-specific error codes (api-contract PP-02, PP-03). The shared ones are in CommonErrorCode. */
public enum BookingErrorCode implements ErrorCode {

    /** Fewer rooms free than requested on some night of the stay (D-05). The error has {@code availableQuantity}. */
    INSUFFICIENT_AVAILABILITY(409);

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
