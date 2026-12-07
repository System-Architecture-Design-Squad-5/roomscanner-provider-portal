package com.roomscanner.pp.common.kafka.consumer;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeFactory;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeStatus;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeValidator;
import com.roomscanner.pp.common.kafka.envelope.MessageKind;
import com.roomscanner.pp.common.support.RecordingKafka;
import com.roomscanner.pp.common.support.RecordingKafka.Sent;
import com.roomscanner.pp.common.support.TestJson;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

class EnvelopeResponderTest {

    private final EnvelopeJson json = TestJson.envelopeJson();
    private final RecordingKafka kafka = new RecordingKafka(json);
    private final MapProcessedStore processed = new MapProcessedStore();
    private final EnvelopeFactory cp = new EnvelopeFactory("CP");
    private final EnvelopeResponder responder = new EnvelopeResponder(kafka.operations(), new EnvelopeFactory("PP"),
            json, processed);
    private final AtomicInteger handlerCalls = new AtomicInteger();

    private Envelope<JsonNode> request(Instant deadline) {
        return cp.request("GET_ROOM", "rs.search.response.v1", json.toTree(Map.of("roomId", "r1")), deadline, null,
                null);
    }

    private static ConsumerRecord<String, String> record(Envelope<JsonNode> e) {
        return new ConsumerRecord<>("rs.search.request.v1", 0, 0, e.correlationId().toString(), "{}");
    }

    @Test
    void repliesOnReplyToWithSameKeyAndCachesTheOutcome() throws Exception {
        Envelope<JsonNode> req = request(Instant.now().plusSeconds(12));

        responder.respond(record(req), req, () -> {
            handlerCalls.incrementAndGet();
            return Outcome.ok(Map.of("roomId", "r1", "name", "Garden Single"));
        });

        Sent reply = kafka.next(1000);
        assertThat(reply.topic()).isEqualTo("rs.search.response.v1");
        assertThat(reply.key()).isEqualTo(req.correlationId().toString());
        assertThat(reply.envelope().type()).isEqualTo("GET_ROOM_RESULT");
        assertThat(reply.envelope().causationId()).isEqualTo(req.messageId());
        assertThat(EnvelopeValidator.problems(reply.envelope(), MessageKind.RESPONSE)).isEmpty();
        assertThat(processed.find("CP", "GET_ROOM", req.correlationId())).isPresent();
    }

    @Test
    void resendIsReplayedWithoutRunningTheHandlerAgain() throws Exception {
        Envelope<JsonNode> req = request(Instant.now().plusSeconds(12));
        responder.respond(record(req), req, () -> {
            handlerCalls.incrementAndGet();
            return Outcome.ok(Map.of("roomId", "r1"));
        });
        Envelope<JsonNode> firstReply = kafka.next(1000).envelope();

        Envelope<JsonNode> resend = cp.resend(req);
        responder.respond(record(resend), resend, () -> {
            handlerCalls.incrementAndGet();
            return Outcome.ok(Map.of("roomId", "changed"));
        });
        Envelope<JsonNode> replay = kafka.next(1000).envelope();

        assertThat(handlerCalls).hasValue(1);
        assertThat(replay.messageId()).isNotEqualTo(firstReply.messageId());
        assertThat(replay.causationId()).isEqualTo(resend.messageId());
        assertThat(replay.correlationId()).isEqualTo(req.correlationId());
        assertThat(replay.payload()).isEqualTo(firstReply.payload());
    }

    @Test
    void businessErrorBecomesAnErrorReplyWithTheAttemptAsRequestId() throws Exception {
        Envelope<JsonNode> req = request(Instant.now().plusSeconds(12));
        responder.respond(record(req), req, () -> {
            throw new ApiException(CommonErrorCode.RESOURCE_NOT_FOUND, "Room not found.");
        });

        Envelope<JsonNode> reply = kafka.next(1000).envelope();
        assertThat(reply.status()).isEqualTo(EnvelopeStatus.ERROR);
        JsonNode error = reply.payload().get("error");
        assertThat(error.get("code").asText()).isEqualTo("RESOURCE_NOT_FOUND");
        assertThat(error.get("httpStatus").asInt()).isEqualTo(404);
        assertThat(error.get("requestId").asText()).isEqualTo(req.messageId().toString());

        // Replay of the cached error answers the new attempt.
        Envelope<JsonNode> resend = cp.resend(req);
        responder.respond(record(resend), resend, () -> Outcome.ok(Map.of()));
        JsonNode replayed = kafka.next(1000).envelope().payload().get("error");
        assertThat(replayed.get("requestId").asText()).isEqualTo(resend.messageId().toString());
    }

    @Test
    void transientErrorsAreNotCached() throws Exception {
        Envelope<JsonNode> req = request(Instant.now().plusSeconds(12));
        responder.respond(record(req), req, () -> {
            throw new ApiException(CommonErrorCode.SERVICE_UNAVAILABLE, "Shard down.");
        });
        kafka.next(1000);

        assertThat(processed.find("CP", "GET_ROOM", req.correlationId())).isEmpty();
    }

    @Test
    void requestPastItsDeadlineIsSkipped() throws Exception {
        Envelope<JsonNode> req = request(Instant.now().minusSeconds(1));
        responder.respond(record(req), req, () -> {
            handlerCalls.incrementAndGet();
            return Outcome.ok(Map.of());
        });

        assertThat(kafka.next(200)).isNull();
        assertThat(handlerCalls).hasValue(0);
    }

    static class MapProcessedStore implements ProcessedStore {
        private final Map<String, StoredOutcome> map = new ConcurrentHashMap<>();

        @Override
        public Optional<StoredOutcome> find(String source, String type, UUID correlationId) {
            return Optional.ofNullable(map.get(ProcessedStore.key(source, type, correlationId)));
        }

        @Override
        public void save(String source, String type, UUID correlationId, StoredOutcome outcome) {
            map.put(ProcessedStore.key(source, type, correlationId), outcome);
        }
    }
}
