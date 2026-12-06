package com.roomscanner.pp.common.kafka.requestreply;

import com.roomscanner.pp.common.error.ApiError;

/** The partner answered with a final {@code ERROR} reply. {@link #error()} is its standard error body. */
public class PartnerErrorException extends RuntimeException {

    private final ApiError error;

    public PartnerErrorException(String type, ApiError error) {
        super(type + " failed: " + error);
        this.error = error;
    }

    public ApiError error() {
        return error;
    }
}
