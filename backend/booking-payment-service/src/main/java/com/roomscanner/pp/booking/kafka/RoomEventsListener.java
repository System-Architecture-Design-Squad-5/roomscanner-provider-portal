package com.roomscanner.pp.booking.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.booking.application.CatalogueReplicaService;
import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.common.kafka.consumer.EnvelopeListenerSupport;
import com.roomscanner.pp.common.kafka.consumer.TopicRule;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.tracing.TraceContext;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Branch and room changes published by catalogue-search-service on {@code pp.room.events.v1}. Each one updates
 * booking's copy ({@code BranchInfo}, {@code RoomInventory}) through the {@link CatalogueReplicaService}, which
 * availability, holds and quotes read instead of catalogue's database.
 *
 * <p>All instances of this service share the consumer group, so each event is handled once per service. A message
 * that is invalid or can't be applied is retried 3 times, then sent to {@code pp.room.events.v1.dlq}.
 */
@Component
public class RoomEventsListener {

    public static final String TOPIC = "pp.room.events.v1";
    /** Event types catalogue-search-service publishes on this topic (component diagram T45). */
    static final TopicRule RULE = TopicRule.events(TOPIC, "PP",
            "BRANCH_CREATED", "BRANCH_UPDATED", "BRANCH_ARCHIVED", "ROOM_CREATED", "ROOM_UPDATED", "ROOM_ARCHIVED");

    private static final Logger log = LoggerFactory.getLogger(RoomEventsListener.class);

    private final EnvelopeListenerSupport listenerSupport;
    private final EnvelopeJson json;
    private final CatalogueReplicaService replicas;

    public RoomEventsListener(EnvelopeListenerSupport listenerSupport, EnvelopeJson json,
                              CatalogueReplicaService replicas) {
        this.listenerSupport = listenerSupport;
        this.json = json;
        this.replicas = replicas;
    }

    @KafkaListener(topics = TOPIC, groupId = "pp-booking-service")
    void onRoomEvent(ConsumerRecord<String, String> record) {
        Envelope<JsonNode> event = listenerSupport.read(record, RULE);
        TraceContext.run(event.traceId(), () -> {
            switch (event.type()) {
                case "BRANCH_CREATED", "BRANCH_UPDATED" ->
                        replicas.applyBranch(json.payload(event, CatalogueEvents.Branch.class));
                case "ROOM_CREATED", "ROOM_UPDATED" ->
                        replicas.applyRoom(json.payload(event, CatalogueEvents.Room.class), false);
                case "ROOM_ARCHIVED" ->
                        replicas.applyRoom(json.payload(event, CatalogueEvents.Room.class), true);
                // Branch archiving isn't built yet (catalogue doesn't publish it); accepted so it isn't dead-lettered.
                default -> log.info("Ignored {} (messageId {})", event.type(), event.messageId());
            }
            log.debug("Applied {} for {} (partition {}, offset {})", event.type(), event.correlationId(),
                    record.partition(), record.offset());
        });
    }
}
