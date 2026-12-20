package com.roomscanner.pp.common.error;

/** Error codes shared by every operation (01-conventions.md §5.1, §6) plus PP-internal REST codes. */
public enum CommonErrorCode implements ErrorCode {

    VALIDATION_ERROR(400),
    INVALID_CURSOR(400),
    RESOURCE_NOT_FOUND(404),
    IDEMPOTENCY_CONFLICT(409),
    STATE_CONFLICT(409),
    BUSINESS_RULE_VIOLATION(422),
    SERVICE_UNAVAILABLE(503),
    UPSTREAM_TIMEOUT(504),

    // PP REST API only. Never sent on Kafka: the broker handles partner auth, and there is no 429 between portals.
    UNAUTHORIZED(401),
    FORBIDDEN(403),
    METHOD_NOT_ALLOWED(405),
    PAYLOAD_TOO_LARGE(413),
    UNSUPPORTED_MEDIA_TYPE(415),
    RATE_LIMITED(429),
    INTERNAL_ERROR(500);

    private final int httpStatus;

    CommonErrorCode(int httpStatus) {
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
