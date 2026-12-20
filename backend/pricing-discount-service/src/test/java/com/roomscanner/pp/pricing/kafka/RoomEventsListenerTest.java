package com.roomscanner.pp.pricing.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.common.kafka.consumer.EnvelopeListenerSupport;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeValidationException;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class RoomEventsListenerTest {

    private final RoomEventsListener listener =
            new RoomEventsListener(new EnvelopeListenerSupport(new EnvelopeJson(new ObjectMapper())));

    @Test
    void logsARoomEvent(CapturedOutput output) {
        listener.onRoomEvent(record(event("ROOM_CREATED", "PP")));

        assertThat(output).contains("Received ROOM_CREATED for room room-1");
    }

    @Test
    void acceptsBranchEvents(CapturedOutput output) {
        listener.onRoomEvent(record(event("BRANCH_CREATED", "PP")));

        assertThat(output).contains("Received BRANCH_CREATED");
    }

    @Test
    void rejectsAnEventFromAnotherSourceSoItIsDeadLettered() {
        assertThatThrownBy(() -> listener.onRoomEvent(record(event("ROOM_CREATED", "CP"))))
                .isInstanceOf(EnvelopeValidationException.class)
                .hasMessageContaining("source CP");
    }

    @Test
    void rejectsAnUnknownType() {
        assertThatThrownBy(() -> listener.onRoomEvent(record(event("BOOKING_CREATED", "PP"))))
                .isInstanceOf(EnvelopeValidationException.class)
                .hasMessageContaining("BOOKING_CREATED");
    }

    private static ConsumerRecord<String, String> record(String value) {
        return new ConsumerRecord<>(RoomEventsListener.TOPIC, 0, 42L, "room-1", value);
    }

    private static String event(String type, String source) {
        return """
                {"messageId":"%s","correlationId":"%s","traceId":"%s","type":"%s","schemaVersion":"1.0",
                 "source":"%s","timestamp":"2026-12-08T00:00:00Z","payload":{"roomId":"room-1"}}
                """.formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), type, source);
    }
}
