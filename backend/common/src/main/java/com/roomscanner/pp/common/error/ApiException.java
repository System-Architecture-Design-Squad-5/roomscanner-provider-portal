package com.roomscanner.pp.common.error;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Throw this for an expected business or validation failure. REST controllers turn it into the standard
 * error response ({@link GlobalExceptionHandler}); Kafka responders turn it into an {@code ERROR} reply.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<ErrorDetail> details;
    private final Map<String, Object> extensions = new LinkedHashMap<>();

    public ApiException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of());
    }

    public ApiException(ErrorCode errorCode, String message, List<ErrorDetail> details) {
        super(message);
        this.errorCode = errorCode;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    /** Adds an operation-specific error field. Returns {@code this}. */
    public ApiException with(String name, Object value) {
        extensions.put(name, value);
        return this;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public List<ErrorDetail> details() {
        return details;
    }

    public ApiError toApiError(String requestId, Instant timestamp) {
        ApiError error = ApiError.of(errorCode, getMessage(), details, requestId, timestamp);
        extensions.forEach(error::with);
        return error;
    }
}
