package com.roomscanner.pp.common.kafka.requestreply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.common.error.ApiError;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorBody;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeFactory;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeStatus;
import com.roomscanner.pp.common.support.InMemoryPendingStore;
import com.roomscanner.pp.common.support.RecordingKafka;
import com.roomscanner.pp.common.support.RecordingKafka.Sent;
import com.roomscanner.pp.common.support.TestJson;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class KafkaRequesterTest {

    private static final RetryPolicy FAST = new RetryPolicy(Duration.ofMillis(300), 3,
            List.of(Duration.ofMillis(50), Duration.ofMillis(50)), Duration.ofSeconds(5));

    private final EnvelopeJson json = TestJson.envelopeJson();
    private final RecordingKafka kafka = new RecordingKafka(json);
    private final InMemoryPendingStore store = new InMemoryPendingStore();
    private final EnvelopeFactory pp = new EnvelopeFactory("PP");
    private final EnvelopeFactory cp = new EnvelopeFactory("CP");
    private final KafkaRequester requester = new KafkaRequester(kafka.operations(), pp, json, store, "CP",
            "instance-a", Duration.ofMillis(20));

    @AfterEach
    void close() {
        requester.close();
    }

    private static KafkaRequest booking(UUID idempotencyKey) {
        return new KafkaRequest("rs.booking.request.v1", "rs.booking.response.v1", "CREATE_BOOKING", "customer-1",
                Map.of("quoteId", "q1"), FAST, null, idempotencyKey);
    }

    private static KafkaRequest membership(RetryPolicy policy) {
        return new KafkaRequest("rs.membership.request.v1", "rs.membership.response.v1", "GET_MEMBERSHIP",
                "customer-1", Map.of("customerId", "customer-1"), policy, null, null);
    }

    private Envelope<JsonNode> ok(Envelope<JsonNode> request, Object payload) {
        return cp.response(request, EnvelopeFactory.resultTypeOf(request.type()), EnvelopeStatus.OK,
                json.toTree(payload));
    }

    private Envelope<JsonNode> error(Envelope<JsonNode> request, CommonErrorCode code) {
        ApiError err = ApiError.of(code, "x", List.of(), request.messageId().toString(), Instant.now());
        return cp.response(request, EnvelopeFactory.resultTypeOf(request.type()), EnvelopeStatus.ERROR,
                json.toTree(new ErrorBody(err)));
    }

    @Test
    void timeoutResendKeepsCorrelationAndIncrementsAttempt() throws Exception {
        UUID idem = UUID.randomUUID();
        CompletableFuture<Envelope<JsonNode>> future = requester.send(booking(idem));

        Sent first = kafka.next(1000);
        Sent second = kafka.next(2000); // no reply → resent after the 300 ms attempt timeout

        assertThat(first.topic()).isEqualTo("rs.booking.request.v1");
        assertThat(first.key()).isEqualTo("customer-1");
        assertThat(first.envelope().attempt()).isEqualTo(1);
        assertThat(second.envelope().attempt()).isEqualTo(2);
        assertThat(second.envelope().messageId()).isNotEqualTo(first.envelope().messageId());
        assertThat(second.envelope().correlationId()).isEqualTo(first.envelope().correlationId());
        assertThat(second.envelope().traceId()).isEqualTo(first.envelope().traceId());
        assertThat(second.envelope().deadline()).isEqualTo(first.envelope().deadline());
        assertThat(second.envelope().payload()).isEqualTo(first.envelope().payload());
        assertThat(second.envelope().idempotencyKey()).isEqualTo(idem);
        assertThat(second.envelope().replyTo()).isEqualTo("rs.booking.response.v1");

        assertThat(requester.onReply(ok(second.envelope(), Map.of("bookingId", "b1")))).isTrue();
        Envelope<JsonNode> reply = future.get(1, TimeUnit.SECONDS);
        assertThat(reply.payload().get("bookingId").asText()).isEqualTo("b1");
        assertThat(store.contains(PendingStore.key("PP", "CREATE_BOOKING", reply.correlationId()))).isFalse();
    }

    @Test
    void finalReplyToAnOlderAttemptStillCompletes() throws Exception {
        CompletableFuture<Envelope<JsonNode>> future = requester.send(booking(UUID.randomUUID()));
        Sent first = kafka.next(1000);
        kafka.next(2000); // attempt 2

        requester.onReply(ok(first.envelope(), Map.of("bookingId", "b1")));

        assertThat(future.get(1, TimeUnit.SECONDS).causationId()).isEqualTo(first.envelope().messageId());
    }

    @Test
    void retryableReplyTriggersOneResendAndOlderRepliesDoNot() throws Exception {
        RetryPolicy slowTimeout = new RetryPolicy(Duration.ofSeconds(2), 3,
                List.of(Duration.ofMillis(50), Duration.ofMillis(50)), Duration.ofSeconds(10));
        CompletableFuture<Envelope<JsonNode>> future = requester.send(membership(slowTimeout));
        Sent first = kafka.next(1000);

        requester.onReply(error(first.envelope(), CommonErrorCode.SERVICE_UNAVAILABLE));
        Sent second = kafka.next(1000);
        assertThat(second.envelope().attempt()).isEqualTo(2);

        // A duplicate 503 for attempt 1 must not cause attempt 3.
        requester.onReply(error(first.envelope(), CommonErrorCode.SERVICE_UNAVAILABLE));
        assertThat(kafka.next(300)).isNull();

        requester.onReply(ok(second.envelope(), Map.of("tier", "PREMIUM")));
        assertThat(future.get(1, TimeUnit.SECONDS).status()).isEqualTo(EnvelopeStatus.OK);
    }

    @Test
    void nonRetryableErrorIsFinal() {
        RetryPolicy policy = new RetryPolicy(Duration.ofSeconds(2), 3,
                List.of(Duration.ofMillis(50), Duration.ofMillis(50)), Duration.ofSeconds(10));
        new Thread(() -> {
            try {
                Sent first = kafka.next(1000);
                requester.onReply(error(first.envelope(), CommonErrorCode.RESOURCE_NOT_FOUND));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }).start();

        assertThatThrownBy(() -> requester.call(membership(policy), JsonNode.class))
                .isInstanceOf(PartnerErrorException.class)
                .satisfies(e -> assertThat(((PartnerErrorException) e).error().getCode())
                        .isEqualTo("RESOURCE_NOT_FOUND"));
    }

    @Test
    void failsWith503AfterTheAttemptLimit() throws Exception {
        CompletableFuture<Envelope<JsonNode>> future = requester.send(membership(FAST));

        assertThatThrownBy(() -> future.get(5, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .cause()
                .isInstanceOf(RequestFailedException.class)
                .satisfies(e -> {
                    RequestFailedException rfe = (RequestFailedException) e;
                    assertThat(rfe.attempts()).isEqualTo(3);
                    assertThat(rfe.errorCode()).isEqualTo(CommonErrorCode.SERVICE_UNAVAILABLE);
                });
        assertThat(kafka.pending()).isEqualTo(3);
        assertThat(requester.inFlightCount()).isZero();
    }

    @Test
    void stopsAtTheDeadlineEvenWithAttemptsLeft() {
        RetryPolicy shortDeadline = new RetryPolicy(Duration.ofMillis(200), 3,
                List.of(Duration.ofMillis(500), Duration.ofMillis(500)), Duration.ofMillis(400));

        assertThatThrownBy(() -> requester.call(membership(shortDeadline), JsonNode.class))
                .isInstanceOf(RequestFailedException.class);
        assertThat(kafka.pending()).isEqualTo(1);
    }

    @Test
    void picksUpAReplyConsumedByAnotherInstance() throws Exception {
        RetryPolicy policy = new RetryPolicy(Duration.ofSeconds(2), 3,
                List.of(Duration.ofMillis(50), Duration.ofMillis(50)), Duration.ofSeconds(10));
        CompletableFuture<Envelope<JsonNode>> future = requester.send(membership(policy));
        Sent first = kafka.next(1000);

        // Instance B shares the pending store but is not waiting for this request.
        KafkaRequester instanceB = new KafkaRequester(new RecordingKafka(json).operations(), pp, json, store, "CP",
                "instance-b", Duration.ofMillis(20));
        try {
            assertThat(instanceB.onReply(ok(first.envelope(), Map.of("tier", "STANDARD")))).isTrue();
        } finally {
            instanceB.close();
        }

        assertThat(future.get(1, TimeUnit.SECONDS).payload().get("tier").asText()).isEqualTo("STANDARD");
    }

    @Test
    void ignoresMismatchedAndLateReplies() throws Exception {
        CompletableFuture<Envelope<JsonNode>> future = requester.send(membership(FAST));
        Envelope<JsonNode> first = kafka.next(1000).envelope();

        Envelope<JsonNode> good = ok(first, Map.of("tier", "STANDARD"));
        Envelope<JsonNode> unknownAttempt = new Envelope<>(UUID.randomUUID(), good.correlationId(), good.traceId(),
                null, UUID.randomUUID(), good.type(), "1.0", "CP", null, null, null, good.timestamp(), good.status(),
                good.payload());
        Envelope<JsonNode> wrongSource = new EnvelopeFactory("PP").response(first, good.type(), EnvelopeStatus.OK,
                good.payload());

        assertThat(requester.onReply(unknownAttempt)).isFalse();
        assertThat(requester.onReply(wrongSource)).isFalse();
        assertThat(requester.onReply(good)).isTrue();
        future.get(1, TimeUnit.SECONDS);
        assertThat(requester.onReply(good)).isFalse(); // late duplicate
    }

    @Test
    void writeTypeWithoutIdempotencyKeyIsRejectedBeforeSending() {
        assertThatThrownBy(() -> requester.send(booking(null)))
                .hasMessageContaining("idempotencyKey is required on CREATE_BOOKING");
        assertThat(kafka.pending()).isZero();
    }
}
