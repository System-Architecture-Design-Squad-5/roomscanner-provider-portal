package com.roomscanner.pp.common.kafka.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.pp.common.kafka.envelope.EnvelopeFactory;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeValidationException;
import com.roomscanner.pp.common.support.TestJson;
import java.time.Instant;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

class EnvelopeListenerSupportTest {

    private static final TopicRule SEARCH = TopicRule.requests("rs.search.request.v1", "CP", "rs.search.response.v1",
            "SEARCH_PROVIDERS", "GET_BRANCH", "LIST_ROOMS", "GET_ROOM");

    private final EnvelopeJson json = TestJson.envelopeJson();
    private final EnvelopeListenerSupport support = new EnvelopeListenerSupport(json);

    private ConsumerRecord<String, String> record(String value) {
        return new ConsumerRecord<>("rs.search.request.v1", 0, 0, "k", value);
    }

    private String request(String source, String type, String replyTo) {
        return json.write(new EnvelopeFactory(source).request(type, replyTo, Map.of("roomId", "r1"),
                Instant.now().plusSeconds(12), null, null));
    }

    @Test
    void acceptsAValidSearchRequest() {
        assertThat(support.read(record(request("CP", "GET_ROOM", "rs.search.response.v1")), SEARCH).type())
                .isEqualTo("GET_ROOM");
    }

    @Test
    void rejectsWrongSourceTypeAndReplyTo() {
        assertThatThrownBy(() -> support.read(record(request("PP", "CREATE_BOOKING", "rs.booking.response.v1")), SEARCH))
                .isInstanceOf(EnvelopeValidationException.class)
                .hasMessageContaining("source PP may not publish")
                .hasMessageContaining("type CREATE_BOOKING is not carried")
                .hasMessageContaining("replyTo must be rs.search.response.v1");
    }

    @Test
    void rejectsMalformedJson() {
        assertThatThrownBy(() -> support.read(record("{not json"), SEARCH))
                .isInstanceOf(EnvelopeValidationException.class)
                .hasMessageContaining("malformed envelope JSON");
    }
}
