package com.roomscanner.pp.common.kafka.envelope;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.time.Instant;
import java.util.UUID;

/**
 * The JSON envelope around every Kafka message value (api-contract {@code common/04-kafka.md} §1).
 *
 * <p>Absent optional fields are omitted from the JSON, never sent as {@code null} or {@code ""}.
 * Create envelopes with {@link EnvelopeFactory}, check them with {@link EnvelopeValidator} and
 * convert them with {@link EnvelopeJson}.
 *
 * @param messageId one transport attempt; a resend gets a new one
 * @param correlationId one logical operation; copied into the response and kept on every resend
 * @param traceId one business flow; never used for correlation or de-duplication
 * @param idempotencyKey write identity, only on CREATE_QUOTE, CREATE_BOOKING and CANCEL_BOOKING requests
 * @param causationId on responses: the {@code messageId} of the request attempt being answered
 * @param type operation type, e.g. {@code CREATE_BOOKING} or {@code CREATE_BOOKING_RESULT}
 * @param schemaVersion always {@value #SCHEMA_VERSION}
 * @param source {@code PP} or {@code CP} (squad-prefixed on the PMS broker)
 * @param replyTo requests only: the paired response topic
 * @param attempt requests only: 1 on the first send, then +1 per resend
 * @param deadline requests only: absolute UTC deadline for the whole logical request
 * @param timestamp when this message was created (UTC)
 * @param status responses only
 * @param payload request body, response body or the standard error body
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonPropertyOrder({
    "messageId", "correlationId", "traceId", "causationId", "type", "schemaVersion", "source",
    "replyTo", "attempt", "deadline", "idempotencyKey", "timestamp", "status", "payload"
})
public record Envelope<T>(
        UUID messageId,
        UUID correlationId,
        UUID traceId,
        UUID idempotencyKey,
        UUID causationId,
        String type,
        String schemaVersion,
        String source,
        String replyTo,
        Integer attempt,
        Instant deadline,
        Instant timestamp,
        EnvelopeStatus status,
        T payload) {

    public static final String SCHEMA_VERSION = "1.0";

    /** Same envelope with a different payload, e.g. after converting a {@code JsonNode} to a DTO. */
    public <R> Envelope<R> withPayload(R newPayload) {
        return new Envelope<>(messageId, correlationId, traceId, idempotencyKey, causationId, type,
                schemaVersion, source, replyTo, attempt, deadline, timestamp, status, newPayload);
    }

    /** {@code true} when this is an {@code ERROR} response. Not part of the JSON. */
    @JsonIgnore
    public boolean isError() {
        return status == EnvelopeStatus.ERROR;
    }
}
