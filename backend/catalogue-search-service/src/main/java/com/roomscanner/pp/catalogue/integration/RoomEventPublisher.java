package com.roomscanner.pp.catalogue.integration;

import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeFactory;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * RoomEventPublisher (component diagram T45): tells booking-payment, pricing-discount and pms-subscription about
 * branch and room changes on {@code pp.room.events.v1} (BE-U02), so they never read catalogue's database (BE-U03).
 *
 * <p>The RoomService calls it after the transaction commits, so a change that is rolled back is never announced.
 * The record key is the branch ID: every event of a branch lands on the same partition, so consumers see a branch
 * before its rooms and each change in order. {@code correlationId} is the ID of the branch or room that changed.
 */
@Component
public class RoomEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RoomEventPublisher.class);
    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final KafkaTemplate<String, String> kafka;
    private final EnvelopeFactory envelopes;
    private final EnvelopeJson json;

    public RoomEventPublisher(@Qualifier("kafkaTemplate") KafkaTemplate<String, String> kafka,
                              EnvelopeFactory envelopes, EnvelopeJson json) {
        this.kafka = kafka;
        this.envelopes = envelopes;
        this.json = json;
    }

    public void branchCreated(RoomEvents.BranchPayload branch) {
        publish(RoomEvents.BRANCH_CREATED, branch.branchId(), branch.branchId(), branch);
    }

    public void branchUpdated(RoomEvents.BranchPayload branch) {
        publish(RoomEvents.BRANCH_UPDATED, branch.branchId(), branch.branchId(), branch);
    }

    public void roomCreated(RoomEvents.RoomPayload room) {
        publish(RoomEvents.ROOM_CREATED, room.roomId(), room.branchId(), room);
    }

    public void roomUpdated(RoomEvents.RoomPayload room) {
        publish(RoomEvents.ROOM_UPDATED, room.roomId(), room.branchId(), room);
    }

    /**
     * Sends and waits for the broker's acknowledgement. The change is already saved, so a failed send doesn't
     * undo it: it is logged as an error with the event, and the next update of the same branch or room sends the
     * full state again.
     */
    private void publish(String type, UUID aggregateId, UUID branchId, Object payload) {
        Envelope<Object> event = envelopes.event(type, aggregateId, null, payload);
        String value = json.write(event);
        try {
            kafka.send(RoomEvents.TOPIC, branchId.toString(), value).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.debug("Published {} for {} (messageId {})", type, aggregateId, event.messageId());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Interrupted while publishing {} for {}: {}", type, aggregateId, value);
        } catch (ExecutionException | TimeoutException e) {
            log.error("Could not publish {} for {}; event not sent: {}", type, aggregateId, value, e);
        }
    }
}
