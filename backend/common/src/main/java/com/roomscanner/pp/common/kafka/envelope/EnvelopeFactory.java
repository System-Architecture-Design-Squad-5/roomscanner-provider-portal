package com.roomscanner.pp.common.kafka.envelope;

import com.roomscanner.pp.common.tracing.TraceContext;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

/**
 * Builds envelopes that already follow the contract, so services never set the transport fields by hand.
 *
 * <ul>
 *   <li>{@link #request}: new {@code correlationId}, {@code attempt = 1}</li>
 *   <li>{@link #resend}: new {@code messageId}, {@code attempt + 1}, everything else unchanged (INT-U03)</li>
 *   <li>{@link #response}: same {@code correlationId} and {@code traceId}, {@code causationId} = the request's
 *       {@code messageId} (INT-U02)</li>
 *   <li>{@link #event}: one-way, correlated by the aggregate ID</li>
 * </ul>
 *
 * Timestamps are truncated to milliseconds, as the AsyncAPI date-time pattern allows only {@code .SSS}.
 */
public final class EnvelopeFactory {

    public static final String RESULT_SUFFIX = "_RESULT";

    private final String source;
    private final Clock clock;

    public EnvelopeFactory(String source, Clock clock) {
        this.source = Objects.requireNonNull(source, "source");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public EnvelopeFactory(String source) {
        this(source, Clock.systemUTC());
    }

    /** The {@code source} this service writes into every envelope ({@code PP}). */
    public String source() {
        return source;
    }

    /**
     * First attempt of a new logical request.
     *
     * @param traceId the business-flow trace; {@code null} = the current request's trace, or a new one
     * @param idempotencyKey only for CREATE_QUOTE, CREATE_BOOKING and CANCEL_BOOKING, otherwise {@code null}
     */
    public <T> Envelope<T> request(String type, String replyTo, T payload, Instant deadline, UUID traceId,
            UUID idempotencyKey) {
        return new Envelope<>(UUID.randomUUID(), UUID.randomUUID(), trace(traceId), idempotencyKey, null, type,
                Envelope.SCHEMA_VERSION, source, replyTo, 1, millis(deadline), now(), null, payload);
    }

    /** The next attempt of {@code previous}: new {@code messageId} and timestamp, {@code attempt + 1}. */
    public <T> Envelope<T> resend(Envelope<T> previous) {
        return new Envelope<>(UUID.randomUUID(), previous.correlationId(), previous.traceId(),
                previous.idempotencyKey(), previous.causationId(), previous.type(), previous.schemaVersion(),
                previous.source(), previous.replyTo(), previous.attempt() + 1, previous.deadline(), now(), null,
                previous.payload());
    }

    /** Response to {@code request}. Use {@link #resultTypeOf(String)} for the usual {@code *_RESULT} type. */
    public <T> Envelope<T> response(Envelope<?> request, String responseType, EnvelopeStatus status, T payload) {
        return new Envelope<>(UUID.randomUUID(), request.correlationId(), request.traceId(), null,
                request.messageId(), responseType, Envelope.SCHEMA_VERSION, source, null, null, null, now(), status,
                payload);
    }

    /**
     * One-way event.
     *
     * @param correlationId the aggregate ID the contract names for this event (e.g. {@code bookingId})
     */
    public <T> Envelope<T> event(String type, UUID correlationId, UUID traceId, T payload) {
        return new Envelope<>(UUID.randomUUID(), correlationId, trace(traceId), null, null, type,
                Envelope.SCHEMA_VERSION, source, null, null, null, now(), null, payload);
    }

    /** Current time in the envelope's precision (milliseconds). */
    public Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MILLIS);
    }

    /** {@code CREATE_BOOKING} → {@code CREATE_BOOKING_RESULT}. */
    public static String resultTypeOf(String requestType) {
        return requestType + RESULT_SUFFIX;
    }

    /** {@code CREATE_BOOKING_RESULT} → {@code CREATE_BOOKING}. */
    public static String requestTypeOf(String resultType) {
        if (resultType == null || !resultType.endsWith(RESULT_SUFFIX)) {
            throw new IllegalArgumentException("Not a result type: " + resultType);
        }
        return resultType.substring(0, resultType.length() - RESULT_SUFFIX.length());
    }

    private static UUID trace(UUID traceId) {
        return traceId != null ? traceId : TraceContext.currentOrNew();
    }

    private static Instant millis(Instant instant) {
        return instant == null ? null : instant.truncatedTo(ChronoUnit.MILLIS);
    }
}
