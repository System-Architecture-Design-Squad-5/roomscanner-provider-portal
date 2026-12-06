package com.roomscanner.pp.common.kafka.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;

/**
 * Sends a record that failed after the local retries to {@code <topic>.dlq}, with the same key, as
 * {@code { originalEnvelope, errorReason, failedAt }} (04-kafka.md §2). The container then commits the offset,
 * so the partition is not blocked.
 *
 * <p>{@code originalEnvelope} is the original JSON object, or the raw text when the value was not valid JSON.
 */
public class DlqPublisher implements ConsumerRecordRecoverer {

    public static final String DLQ_SUFFIX = ".dlq";

    private static final Logger log = LoggerFactory.getLogger(DlqPublisher.class);

    private final KafkaOperations<String, String> kafka;
    private final ObjectMapper mapper;
    private final Clock clock;

    public DlqPublisher(KafkaOperations<String, String> kafka, ObjectMapper mapper, Clock clock) {
        this.kafka = kafka;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public void accept(ConsumerRecord<?, ?> record, Exception exception) {
        String dlqTopic = record.topic() + DLQ_SUFFIX;
        String key = record.key() == null ? null : record.key().toString();
        String value = dlqValue(record.value(), reason(exception));
        log.warn("Sending {}-{}@{} to {}: {}", record.topic(), record.partition(), record.offset(), dlqTopic,
                reason(exception));
        try {
            kafka.send(dlqTopic, key, value).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing to " + dlqTopic, e);
        } catch (ExecutionException | TimeoutException e) {
            // Rethrow so the container does not commit the offset and tries again later.
            throw new IllegalStateException("Could not publish to " + dlqTopic, e);
        }
    }

    String dlqValue(Object originalValue, String errorReason) {
        ObjectNode node = mapper.createObjectNode();
        node.set("originalEnvelope", original(originalValue));
        node.put("errorReason", errorReason);
        node.put("failedAt", clock.instant().truncatedTo(ChronoUnit.MILLIS).toString());
        try {
            return mapper.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode original(Object value) {
        if (value == null) {
            return mapper.nullNode();
        }
        String text = value.toString();
        try {
            JsonNode parsed = mapper.readTree(text);
            if (parsed != null && parsed.isObject()) {
                return parsed;
            }
        } catch (JsonProcessingException ignored) {
            // not JSON: keep the raw text
        }
        return mapper.getNodeFactory().textNode(text);
    }

    /** The innermost useful message, without Spring's listener wrapping. */
    static String reason(Throwable exception) {
        Throwable t = exception;
        while (t.getCause() != null && t.getCause() != t
                && (t.getMessage() == null || t.getClass().getName().startsWith("org.springframework.kafka"))) {
            t = t.getCause();
        }
        String message = t.getMessage();
        return t.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }
}
