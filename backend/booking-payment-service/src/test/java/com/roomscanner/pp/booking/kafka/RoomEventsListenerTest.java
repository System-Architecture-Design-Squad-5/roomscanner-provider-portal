package com.roomscanner.pp.booking.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.roomscanner.pp.booking.application.CatalogueReplicaService;
import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.common.kafka.consumer.EnvelopeListenerSupport;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeValidationException;
import java.time.LocalTime;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** The listener checks each envelope and hands branch and room events to the CatalogueReplicaService. */
class RoomEventsListenerTest {

    private static final String BRANCH = """
            {"branchId":"%s","providerId":"%s","branchName":"Hoi An Riverside","addressLine":"12 Nguyen Phuc Chu",
             "city":"Hoi An","country":"VN","timeZone":"Asia/Ho_Chi_Minh","checkInTime":"14:00","checkOutTime":"12:00"}
            """.formatted(UUID.randomUUID(), UUID.randomUUID());
    private static final String ROOM = """
            {"roomId":"%s","branchId":"%s","providerId":"%s","country":"VN","name":"Deluxe Double",
             "roomType":"DOUBLE_BED","maxOccupancy":2,"totalQuantity":5,
             "pricePerNight":{"amountMinor":4500,"currency":"USD"},"amenities":["FREE_WIFI"]}
            """.formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

    private final CatalogueReplicaService replicas = mock(CatalogueReplicaService.class);
    private final EnvelopeJson json = new EnvelopeJson(new ObjectMapper().registerModule(new JavaTimeModule()));
    private final RoomEventsListener listener =
            new RoomEventsListener(new EnvelopeListenerSupport(json), json, replicas);

    @Test
    void branchEventsUpdateTheBranchCopy() {
        listener.onRoomEvent(record(event("BRANCH_CREATED", "PP", BRANCH)));

        ArgumentCaptor<CatalogueEvents.Branch> branch = ArgumentCaptor.forClass(CatalogueEvents.Branch.class);
        verify(replicas).applyBranch(branch.capture());
        assertThat(branch.getValue().country()).isEqualTo("VN");
        assertThat(branch.getValue().checkInTime()).isEqualTo(LocalTime.of(14, 0));
    }

    @Test
    void roomEventsUpdateTheRoomCopyAndArchiveMarksIt() {
        listener.onRoomEvent(record(event("ROOM_UPDATED", "PP", ROOM)));
        listener.onRoomEvent(record(event("ROOM_ARCHIVED", "PP", ROOM)));

        ArgumentCaptor<CatalogueEvents.Room> room = ArgumentCaptor.forClass(CatalogueEvents.Room.class);
        verify(replicas).applyRoom(room.capture(), eq(false));
        verify(replicas).applyRoom(any(), eq(true));
        assertThat(room.getValue().totalQuantity()).isEqualTo(5);
        assertThat(room.getValue().pricePerNight().amountMinor()).isEqualTo(4500);
    }

    @Test
    void rejectsAnEventFromAnotherSourceSoItIsDeadLettered() {
        assertThatThrownBy(() -> listener.onRoomEvent(record(event("ROOM_CREATED", "CP", ROOM))))
                .isInstanceOf(EnvelopeValidationException.class)
                .hasMessageContaining("source CP");
        verify(replicas, never()).applyRoom(any(), anyBoolean());
    }

    @Test
    void rejectsAnUnknownType() {
        assertThatThrownBy(() -> listener.onRoomEvent(record(event("BOOKING_CREATED", "PP", ROOM))))
                .isInstanceOf(EnvelopeValidationException.class)
                .hasMessageContaining("BOOKING_CREATED");
    }

    private static ConsumerRecord<String, String> record(String value) {
        return new ConsumerRecord<>(RoomEventsListener.TOPIC, 0, 42L, "branch-1", value);
    }

    private static String event(String type, String source, String payload) {
        return """
                {"messageId":"%s","correlationId":"%s","traceId":"%s","type":"%s","schemaVersion":"1.0",
                 "source":"%s","timestamp":"2026-12-20T00:00:00Z","payload":%s}
                """.formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), type, source, payload);
    }
}
