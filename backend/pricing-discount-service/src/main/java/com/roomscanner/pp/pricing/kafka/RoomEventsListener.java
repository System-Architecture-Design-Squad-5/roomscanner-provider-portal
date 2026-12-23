package com.roomscanner.pp.pricing.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.common.kafka.consumer.EnvelopeListenerSupport;
import com.roomscanner.pp.common.kafka.consumer.TopicRule;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.tracing.TraceContext;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Room changes published by catalogue-search-service on {@code pp.room.events.v1}. SKELETON: logs each event.
 * Later: keep the room list that discount policies are assigned to in sync.
 *
 * <p>All instances of this service share the consumer group, so each event is handled once per service.
 */
@Component
public class RoomEventsListener {

    public static final String TOPIC = "pp.room.events.v1";
    /** Event types catalogue-search-service publishes on this topic (component diagram T45). */
    static final TopicRule RULE = TopicRule.events(TOPIC, "PP",
            "BRANCH_CREATED", "BRANCH_UPDATED", "BRANCH_ARCHIVED", "ROOM_CREATED", "ROOM_UPDATED", "ROOM_ARCHIVED");

    private static final Logger log = LoggerFactory.getLogger(RoomEventsListener.class);

    private final EnvelopeListenerSupport listenerSupport;

    public RoomEventsListener(EnvelopeListenerSupport listenerSupport) {
        this.listenerSupport = listenerSupport;
    }

    @KafkaListener(topics = TOPIC, groupId = "pp-pricing-service")
    void onRoomEvent(ConsumerRecord<String, String> record) {
        Envelope<JsonNode> event = listenerSupport.read(record, RULE); // invalid → 3 retries, then .dlq
        TraceContext.run(event.traceId(), () -> log.info(
                "Received {} for room {} (messageId {}, partition {}, offset {})", event.type(),
                event.payload().path("roomId").asText("?"), event.messageId(), record.partition(), record.offset()));
    }
}
