package com.roomscanner.pp.common.support;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.springframework.kafka.core.KafkaOperations;

/** A mocked {@link KafkaOperations} that records every produced record. */
public final class RecordingKafka {

    public record Sent(String topic, String key, Envelope<JsonNode> envelope) {
    }

    private final BlockingQueue<Sent> sent = new LinkedBlockingQueue<>();
    private final KafkaOperations<String, String> operations;

    @SuppressWarnings("unchecked")
    public RecordingKafka(EnvelopeJson json) {
        operations = mock(KafkaOperations.class);
        when(operations.send(anyString(), any(), anyString())).thenAnswer(inv -> {
            sent.add(new Sent(inv.getArgument(0), inv.getArgument(1), json.read(inv.getArgument(2))));
            return CompletableFuture.completedFuture(null);
        });
    }

    public KafkaOperations<String, String> operations() {
        return operations;
    }

    /** The next produced record, waiting up to {@code millis}; {@code null} if none. */
    public Sent next(long millis) throws InterruptedException {
        return sent.poll(millis, TimeUnit.MILLISECONDS);
    }

    public int pending() {
        return sent.size();
    }
}
