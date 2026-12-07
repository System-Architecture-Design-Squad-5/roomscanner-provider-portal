package com.roomscanner.pp.common.kafka.consumer;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeValidationException;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeValidator;
import java.util.ArrayList;
import java.util.List;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/**
 * First step of every {@code @KafkaListener}: parse the record, check the envelope rules and the
 * {@link TopicRule}. Throws {@link EnvelopeValidationException} on any problem, which the listener container
 * retries 3 times and then sends to {@code <topic>.dlq} (04-kafka.md §4).
 *
 * <pre>{@code
 * @KafkaListener(topics = "rs.search.request.v1", groupId = "pp-search-service")
 * void onSearch(ConsumerRecord<String, String> record) {
 *     Envelope<JsonNode> request = listenerSupport.read(record, SEARCH_RULE);
 *     responder.respond(record, request, () -> Outcome.ok(searchService.search(...)));
 * }
 * }</pre>
 */
public final class EnvelopeListenerSupport {

    private final EnvelopeJson json;

    public EnvelopeListenerSupport(EnvelopeJson json) {
        this.json = json;
    }

    public Envelope<JsonNode> read(ConsumerRecord<String, String> record, TopicRule rule) {
        if (!rule.topic().equals(record.topic())) {
            throw new EnvelopeValidationException(
                    "record from " + record.topic() + " checked against the rule for " + rule.topic());
        }
        Envelope<JsonNode> envelope = json.read(record.value());
        List<String> problems = new ArrayList<>(EnvelopeValidator.problems(envelope, rule.kind()));
        if (envelope.source() != null && !rule.sources().contains(envelope.source())) {
            problems.add("source " + envelope.source() + " may not publish to " + rule.topic());
        }
        if (envelope.type() != null && !rule.types().contains(envelope.type())) {
            problems.add("type " + envelope.type() + " is not carried by " + rule.topic());
        }
        if (rule.replyTo() != null && envelope.replyTo() != null && !rule.replyTo().equals(envelope.replyTo())) {
            problems.add("replyTo must be " + rule.replyTo() + ", got " + envelope.replyTo());
        }
        if (!problems.isEmpty()) {
            throw new EnvelopeValidationException(problems);
        }
        return envelope;
    }
}
