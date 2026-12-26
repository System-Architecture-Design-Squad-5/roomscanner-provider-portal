package com.roomscanner.pp.booking.integration;

import com.roomscanner.pp.booking.config.OutboxProperties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * OutboxPublisher's Kafka side (T44): sends one queued event and waits for the broker's acknowledgement
 * ({@code acks=all}, idempotent producer), so the relay marks an event published only once Kafka has it.
 */
@Component
public class OutboxSender {

    private final KafkaTemplate<String, String> kafka;
    private final long timeoutMillis;

    public OutboxSender(@Qualifier("kafkaTemplate") KafkaTemplate<String, String> kafka, OutboxProperties properties) {
        this.kafka = kafka;
        this.timeoutMillis = properties.sendTimeout().toMillis();
    }

    /**
     * @throws SendFailedException if Kafka didn't acknowledge in time; the event stays queued and is sent again
     */
    public void send(String topic, String key, String value) {
        try {
            kafka.send(topic, key, value).get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SendFailedException("interrupted", e);
        } catch (TimeoutException e) {
            throw new SendFailedException("no acknowledgement from Kafka within " + timeoutMillis + " ms", e);
        } catch (ExecutionException | RuntimeException e) {
            Throwable cause = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
            throw new SendFailedException(cause.getClass().getSimpleName() + ": " + cause.getMessage(), e);
        }
    }

    /** Kafka didn't take the event. */
    public static class SendFailedException extends RuntimeException {
        public SendFailedException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
