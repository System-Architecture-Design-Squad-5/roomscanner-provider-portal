package com.roomscanner.pp.common.kafka.envelope;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Checks the envelope rules from api-contract {@code common/04-kafka.md} §1 and the AsyncAPI
 * {@code KafkaEnvelope} schema. Payload schemas are checked by the service that owns the operation.
 */
public final class EnvelopeValidator {

    /** The only request types that carry an {@code idempotencyKey}, and must carry one. */
    public static final Set<String> WRITE_TYPES = Set.of("CREATE_QUOTE", "CREATE_BOOKING", "CANCEL_BOOKING");

    private EnvelopeValidator() {
    }

    /** Throws {@link EnvelopeValidationException} listing every broken rule. */
    public static void validate(Envelope<?> e, MessageKind kind) {
        List<String> problems = problems(e, kind);
        if (!problems.isEmpty()) {
            throw new EnvelopeValidationException(problems);
        }
    }

    /** Every broken rule, or an empty list. */
    public static List<String> problems(Envelope<?> e, MessageKind kind) {
        List<String> p = new ArrayList<>();
        if (e == null) {
            p.add("envelope is missing");
            return p;
        }
        uuidV4(p, "messageId", e.messageId(), true);
        uuidV4(p, "correlationId", e.correlationId(), true);
        uuidV4(p, "traceId", e.traceId(), true);
        uuidV4(p, "causationId", e.causationId(), false);
        uuidV4(p, "idempotencyKey", e.idempotencyKey(), false);
        notBlank(p, "type", e.type());
        notBlank(p, "source", e.source());
        if (!Envelope.SCHEMA_VERSION.equals(e.schemaVersion())) {
            p.add("schemaVersion must be \"" + Envelope.SCHEMA_VERSION + "\"");
        }
        if (e.timestamp() == null) {
            p.add("timestamp is required");
        }
        if (e.payload() == null) {
            p.add("payload is required");
        }

        switch (kind) {
            case REQUEST -> {
                notBlank(p, "replyTo", e.replyTo());
                if (e.attempt() == null || e.attempt() < 1) {
                    p.add("attempt is required on requests and must be >= 1");
                }
                if (e.deadline() == null) {
                    p.add("deadline is required on requests");
                }
                forbidden(p, "status", e.status(), "requests");
                boolean write = e.type() != null && WRITE_TYPES.contains(e.type());
                if (write && e.idempotencyKey() == null) {
                    p.add("idempotencyKey is required on " + e.type());
                }
                if (!write) {
                    forbidden(p, "idempotencyKey", e.idempotencyKey(), "non-write requests");
                }
            }
            case RESPONSE -> {
                if (e.causationId() == null) {
                    p.add("causationId is required on responses");
                }
                if (e.status() == null) {
                    p.add("status is required on responses");
                }
                forbidRequestFields(p, e, "responses");
            }
            case EVENT -> {
                forbidden(p, "status", e.status(), "events");
                forbidRequestFields(p, e, "events");
            }
        }
        return p;
    }

    private static void forbidRequestFields(List<String> p, Envelope<?> e, String where) {
        forbidden(p, "replyTo", e.replyTo(), where);
        forbidden(p, "attempt", e.attempt(), where);
        forbidden(p, "deadline", e.deadline(), where);
        forbidden(p, "idempotencyKey", e.idempotencyKey(), where);
    }

    private static void uuidV4(List<String> p, String field, UUID value, boolean required) {
        if (value == null) {
            if (required) {
                p.add(field + " is required");
            }
        } else if (value.version() != 4) {
            p.add(field + " must be a UUID v4");
        }
    }

    private static void notBlank(List<String> p, String field, String value) {
        if (value == null || value.isBlank()) {
            p.add(field + " is required");
        }
    }

    private static void forbidden(List<String> p, String field, Object value, String where) {
        if (value != null) {
            p.add(field + " is not allowed on " + where);
        }
    }
}
