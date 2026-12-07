package com.roomscanner.pp.common.error;

/**
 * A stable machine error code with its HTTP status (api-contract {@code common/01-conventions.md} §5).
 *
 * <p>{@link CommonErrorCode} holds the codes every operation shares. A service puts its operation-specific
 * codes (e.g. {@code QUOTE_EXPIRED}) in its own enum that implements this interface.
 */
public interface ErrorCode {

    /** The {@code error.code} value, e.g. {@code VALIDATION_ERROR}. */
    String code();

    /** The {@code error.httpStatus} value. */
    int httpStatus();

    /** {@code 503} and {@code 504} are transient: a requester resends (04-kafka.md §4). */
    default boolean retryable() {
        return isRetryable(httpStatus());
    }

    static boolean isRetryable(int httpStatus) {
        return httpStatus == 503 || httpStatus == 504;
    }
}
