package com.roomscanner.pp.common.error;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The {@code error} object of the standard error body (01-conventions.md §5). Used both in Kafka
 * {@code ERROR} payloads and in PP's REST error responses.
 *
 * <p>Operation-specific fields such as {@code refundRequiredByPayer} or {@code availableQuantity} go in
 * {@link #with(String, Object)} and are written as top-level fields of {@code error}.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@JsonPropertyOrder({"code", "httpStatus", "message", "details", "requestId", "timestamp"})
public final class ApiError {

    private final String code;
    private final int httpStatus;
    private final String message;
    private final List<ErrorDetail> details;
    private final String requestId;
    private final Instant timestamp;
    private final Map<String, Object> extensions = new LinkedHashMap<>();

    @JsonCreator
    public ApiError(@JsonProperty("code") String code, @JsonProperty("httpStatus") int httpStatus,
            @JsonProperty("message") String message, @JsonProperty("details") List<ErrorDetail> details,
            @JsonProperty("requestId") String requestId, @JsonProperty("timestamp") Instant timestamp) {
        this.code = Objects.requireNonNull(code, "code");
        this.httpStatus = httpStatus;
        this.message = message;
        this.details = details == null ? List.of() : List.copyOf(details);
        this.requestId = requestId;
        this.timestamp = timestamp;
    }

    public static ApiError of(ErrorCode code, String message, List<ErrorDetail> details, String requestId,
            Instant timestamp) {
        return new ApiError(code.code(), code.httpStatus(), message, details, requestId, timestamp);
    }

    public String getCode() {
        return code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getMessage() {
        return message;
    }

    public List<ErrorDetail> getDetails() {
        return details;
    }

    public String getRequestId() {
        return requestId;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    /** Operation-specific fields, written next to the standard ones. */
    @JsonAnyGetter
    public Map<String, Object> getExtensions() {
        return Collections.unmodifiableMap(extensions);
    }

    /** Adds an operation-specific field (e.g. {@code refundRequiredByPayer}). Returns {@code this}. */
    @JsonAnySetter
    public ApiError with(String name, Object value) {
        if (value != null) {
            extensions.put(name, value);
        }
        return this;
    }

    /** Copy with a new {@code requestId} and {@code timestamp}, e.g. when replaying a cached error. */
    public ApiError reissued(String newRequestId, Instant newTimestamp) {
        ApiError copy = new ApiError(code, httpStatus, message, details, newRequestId, newTimestamp);
        copy.extensions.putAll(extensions);
        return copy;
    }

    public boolean retryable() {
        return ErrorCode.isRetryable(httpStatus);
    }

    @Override
    public String toString() {
        return code + " (" + httpStatus + "): " + message;
    }
}
