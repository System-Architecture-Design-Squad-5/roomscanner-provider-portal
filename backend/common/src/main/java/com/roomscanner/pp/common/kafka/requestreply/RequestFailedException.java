package com.roomscanner.pp.common.kafka.requestreply;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.util.UUID;

/**
 * No final reply within the attempt limit or deadline (04-kafka.md §4). It is an {@link ApiException} with
 * {@code SERVICE_UNAVAILABLE} (503), which is what the frontend must receive.
 */
public class RequestFailedException extends ApiException {

    private final String type;
    private final UUID correlationId;
    private final int attempts;

    public RequestFailedException(String type, UUID correlationId, int attempts, String reason) {
        super(CommonErrorCode.SERVICE_UNAVAILABLE,
                "The partner system did not answer in time. Please try again.");
        this.type = type;
        this.correlationId = correlationId;
        this.attempts = attempts;
        initCause(new IllegalStateException(type + " " + correlationId + " failed after " + attempts
                + " attempt(s): " + reason));
    }

    public String type() {
        return type;
    }

    public UUID correlationId() {
        return correlationId;
    }

    public int attempts() {
        return attempts;
    }
}
