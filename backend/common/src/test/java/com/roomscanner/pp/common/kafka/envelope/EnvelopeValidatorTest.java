package com.roomscanner.pp.common.kafka.envelope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EnvelopeValidatorTest {

    private static final ObjectNode PAYLOAD = JsonNodeFactory.instance.objectNode().put("roomId", "x");
    private static final Instant NOW = Instant.parse("2026-12-01T03:00:00Z");

    private static Envelope<ObjectNode> request(String type, String replyTo, Integer attempt, Instant deadline,
            UUID idempotencyKey) {
        return new Envelope<>(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), idempotencyKey, null, type,
                "1.0", "CP", replyTo, attempt, deadline, NOW, null, PAYLOAD);
    }

    @Test
    void validRequestPasses() {
        assertThat(EnvelopeValidator.problems(
                request("GET_ROOM", "rs.search.response.v1", 1, NOW.plusSeconds(12), null), MessageKind.REQUEST))
                .isEmpty();
    }

    @Test
    void requestWithoutReplyToIsRejected() {
        assertThatThrownBy(() -> EnvelopeValidator.validate(
                request("GET_ROOM", null, 1, NOW.plusSeconds(12), null), MessageKind.REQUEST))
                .isInstanceOf(EnvelopeValidationException.class)
                .hasMessageContaining("replyTo is required");
    }

    @Test
    void requestWithoutAttemptOrDeadlineIsRejected() {
        assertThat(EnvelopeValidator.problems(request("GET_ROOM", "rs.search.response.v1", null, null, null),
                MessageKind.REQUEST))
                .anyMatch(p -> p.startsWith("attempt"))
                .anyMatch(p -> p.startsWith("deadline"));
    }

    @Test
    void writeRequestNeedsIdempotencyKey() {
        assertThat(EnvelopeValidator.problems(
                request("CREATE_BOOKING", "rs.booking.response.v1", 1, NOW.plusSeconds(45), null), MessageKind.REQUEST))
                .containsExactly("idempotencyKey is required on CREATE_BOOKING");
    }

    @Test
    void readRequestMustNotCarryIdempotencyKey() {
        assertThat(EnvelopeValidator.problems(
                request("GET_BOOKING", "rs.booking.response.v1", 1, NOW.plusSeconds(12), UUID.randomUUID()),
                MessageKind.REQUEST))
                .containsExactly("idempotencyKey is not allowed on non-write requests");
    }

    @Test
    void responseNeedsCausationAndStatusAndNoRequestFields() {
        Envelope<ObjectNode> response = new Envelope<>(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null,
                null, "GET_ROOM_RESULT", "1.0", "PP", "rs.search.response.v1", 1, null, NOW, null, PAYLOAD);
        assertThat(EnvelopeValidator.problems(response, MessageKind.RESPONSE)).containsExactlyInAnyOrder(
                "causationId is required on responses",
                "status is required on responses",
                "replyTo is not allowed on responses",
                "attempt is not allowed on responses");
    }

    @Test
    void eventMustNotCarryStatus() {
        Envelope<ObjectNode> event = new Envelope<>(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null,
                null, "BOOKING_CONFIRMED", "1.0", "PP", null, null, null, NOW, EnvelopeStatus.OK, PAYLOAD);
        assertThat(EnvelopeValidator.problems(event, MessageKind.EVENT))
                .containsExactly("status is not allowed on events");
    }

    @Test
    void schemaVersionAndUuidVersionAreChecked() {
        UUID v3 = UUID.nameUUIDFromBytes("not-random".getBytes());
        Envelope<ObjectNode> e = new Envelope<>(v3, UUID.randomUUID(), UUID.randomUUID(), null, null,
                "BOOKING_CONFIRMED", "2.0", "PP", null, null, null, NOW, null, PAYLOAD);
        assertThat(EnvelopeValidator.problems(e, MessageKind.EVENT)).containsExactlyInAnyOrder(
                "messageId must be a UUID v4", "schemaVersion must be \"1.0\"");
    }
}
