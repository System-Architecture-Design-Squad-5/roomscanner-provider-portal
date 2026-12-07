package com.roomscanner.pp.common.kafka.consumer;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.common.error.ApiError;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.ErrorBody;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeFactory;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeStatus;
import com.roomscanner.pp.common.tracing.TraceContext;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaOperations;

/**
 * Answers a request on its {@code replyTo} topic with the contract's response rules (04-kafka.md §3–4):
 *
 * <ul>
 *   <li>a request past its {@code deadline} is skipped;</li>
 *   <li>a resend whose final outcome is cached is replayed with a new {@code messageId} and {@code timestamp},
 *       {@code causationId} = the current attempt, and {@code error.requestId} = the current attempt;</li>
 *   <li>otherwise the handler runs; an {@link ApiException} becomes an {@code ERROR} reply;</li>
 *   <li>final outcomes are cached for 24 h; transient errors (503/504) are not.</li>
 * </ul>
 *
 * The reply uses the request's record key, so it lands on the matching partition. Other exceptions from the
 * handler propagate: the container retries, then dead-letters the request, and the requester times out.
 */
public class EnvelopeResponder {

    private static final Logger log = LoggerFactory.getLogger(EnvelopeResponder.class);

    private final KafkaOperations<String, String> kafka;
    private final EnvelopeFactory factory;
    private final EnvelopeJson json;
    private final ProcessedStore processed;

    public EnvelopeResponder(KafkaOperations<String, String> kafka, EnvelopeFactory factory, EnvelopeJson json,
            ProcessedStore processed) {
        this.kafka = kafka;
        this.factory = factory;
        this.json = json;
        this.processed = processed;
    }

    /** Replies with type {@code <request type>_RESULT}. */
    public void respond(ConsumerRecord<String, String> record, Envelope<JsonNode> request, Supplier<Outcome> handler) {
        respond(record, request, EnvelopeFactory.resultTypeOf(request.type()), handler);
    }

    public void respond(ConsumerRecord<String, String> record, Envelope<JsonNode> request, String responseType,
            Supplier<Outcome> handler) {
        TraceContext.run(request.traceId(), () -> doRespond(record, request, responseType, handler));
    }

    private void doRespond(ConsumerRecord<String, String> record, Envelope<JsonNode> request, String responseType,
            Supplier<Outcome> handler) {
        if (request.deadline() != null && factory.now().isAfter(request.deadline())) {
            log.info("Skipping {} {} (attempt {}): deadline {} has passed", request.type(), request.correlationId(),
                    request.attempt(), request.deadline());
            return;
        }

        Optional<StoredOutcome> cached = processed.find(request.source(), request.type(), request.correlationId());
        if (cached.isPresent()) {
            log.debug("Replaying cached outcome of {} {}", request.type(), request.correlationId());
            send(record, request, replay(cached.get(), request));
            return;
        }

        StoredOutcome outcome = run(request, responseType, handler);
        boolean finalOutcome = outcome.status() == EnvelopeStatus.OK || !isRetryableError(outcome.payload());
        if (finalOutcome) {
            processed.save(request.source(), request.type(), request.correlationId(), outcome);
        }
        send(record, request, outcome);
    }

    private StoredOutcome run(Envelope<JsonNode> request, String responseType, Supplier<Outcome> handler) {
        Outcome outcome;
        try {
            outcome = handler.get();
        } catch (ApiException e) {
            outcome = Outcome.error(e.toApiError(request.messageId().toString(), factory.now()));
        }
        return switch (outcome) {
            case Outcome.Ok ok -> new StoredOutcome(responseType, EnvelopeStatus.OK, json.toTree(ok.payload()));
            case Outcome.Error err -> new StoredOutcome(responseType, EnvelopeStatus.ERROR,
                    json.toTree(new ErrorBody(err.error().reissued(request.messageId().toString(), factory.now()))));
        };
    }

    private StoredOutcome replay(StoredOutcome cached, Envelope<JsonNode> request) {
        if (cached.status() != EnvelopeStatus.ERROR) {
            return cached;
        }
        ErrorBody body = json.mapper().convertValue(cached.payload(), ErrorBody.class);
        ApiError reissued = body.error().reissued(request.messageId().toString(), factory.now());
        return new StoredOutcome(cached.responseType(), cached.status(), json.toTree(new ErrorBody(reissued)));
    }

    private void send(ConsumerRecord<String, String> record, Envelope<JsonNode> request, StoredOutcome outcome) {
        Envelope<JsonNode> response = factory.response(request, outcome.responseType(), outcome.status(),
                outcome.payload());
        try {
            kafka.send(request.replyTo(), record.key(), json.write(response)).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while replying to " + request.correlationId(), e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Could not reply to " + request.correlationId(), e);
        }
    }

    private static boolean isRetryableError(JsonNode errorBody) {
        int status = errorBody.path("error").path("httpStatus").asInt(0);
        return status == 503 || status == 504;
    }
}
