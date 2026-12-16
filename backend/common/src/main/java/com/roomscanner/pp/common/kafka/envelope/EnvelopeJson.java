package com.roomscanner.pp.common.kafka.envelope;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;

/**
 * Reads and writes envelopes as JSON with the contract's format rules: ISO-8601 UTC timestamps
 * ({@code ...Z}), optional fields omitted rather than {@code null}.
 *
 * <p>Works on its own copy of the service's {@link ObjectMapper}, so a service-wide Jackson setting
 * cannot change the wire format.
 */
public final class EnvelopeJson {

    private static final TypeReference<Envelope<JsonNode>> ENVELOPE_OF_TREE = new TypeReference<>() {
    };

    private final ObjectMapper mapper;

    public EnvelopeJson(ObjectMapper base) {
        this.mapper = base.copy()
                .findAndRegisterModules()
                .setDefaultPropertyInclusion(JsonInclude.Value.construct(JsonInclude.Include.NON_NULL,
                        JsonInclude.Include.USE_DEFAULTS))
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .disable(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE);
    }

    /** Envelope to JSON text, ready to produce. */
    public String write(Envelope<?> envelope) {
        try {
            return mapper.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Cannot serialise envelope " + envelope.type(), e);
        }
    }

    /**
     * JSON text to an envelope with an untyped payload.
     *
     * @throws EnvelopeValidationException if the text is not a JSON envelope object
     */
    public Envelope<JsonNode> read(String json) {
        if (json == null || json.isBlank()) {
            throw new EnvelopeValidationException("message value is empty");
        }
        try {
            JsonNode tree = mapper.readTree(json);
            if (tree == null || !tree.isObject()) {
                throw new EnvelopeValidationException("message value is not a JSON object");
            }
            return mapper.convertValue(tree, ENVELOPE_OF_TREE);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new EnvelopeValidationException("malformed envelope JSON: " + rootMessage(e));
        }
    }

    /**
     * Converts the payload to a DTO.
     *
     * @throws ApiException with {@code VALIDATION_ERROR} if the payload does not fit the DTO, so the
     *     responder can reply with a business error instead of dead-lettering the message
     */
    public <T> T payload(Envelope<JsonNode> envelope, Class<T> type) {
        try {
            return mapper.treeToValue(envelope.payload(), type);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new ApiException(CommonErrorCode.VALIDATION_ERROR,
                    "Payload of " + envelope.type() + " is invalid: " + rootMessage(e));
        }
    }

    /** Any object to a JSON tree, e.g. a response DTO before putting it in an envelope. */
    public JsonNode toTree(Object value) {
        return mapper.valueToTree(value);
    }

    /** The mapper with the wire-format settings. */
    public ObjectMapper mapper() {
        return mapper;
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        String msg = t.getMessage();
        if (msg == null) {
            return t.getClass().getSimpleName();
        }
        int newline = msg.indexOf('\n');
        return newline > 0 ? msg.substring(0, newline) : msg;
    }
}
