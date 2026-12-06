package com.roomscanner.pp.common.kafka.envelope;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.pp.common.support.TestJson;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EnvelopeFactoryTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-01T03:00:00.123456789Z"), ZoneOffset.UTC);
    private final EnvelopeFactory cp = new EnvelopeFactory("CP", clock);
    private final EnvelopeFactory pp = new EnvelopeFactory("PP", clock);

    @Test
    void requestStartsAtAttemptOneWithMillisecondTimestamps() {
        Envelope<Map<String, String>> req = cp.request("GET_ROOM", "rs.search.response.v1", Map.of("roomId", "r1"),
                Instant.parse("2026-12-01T03:00:12.999999Z"), null, null);

        assertThat(req.attempt()).isEqualTo(1);
        assertThat(req.timestamp()).isEqualTo(Instant.parse("2026-12-01T03:00:00.123Z"));
        assertThat(req.deadline()).isEqualTo(Instant.parse("2026-12-01T03:00:12.999Z"));
        assertThat(req.traceId()).isNotNull();
        assertThat(EnvelopeValidator.problems(req, MessageKind.REQUEST)).isEmpty();
        assertThat(TestJson.envelopeJson().write(req)).contains("\"timestamp\":\"2026-12-01T03:00:00.123Z\"");
    }

    @Test
    void resendKeepsIdentityAndIncrementsAttempt() {
        UUID trace = UUID.randomUUID();
        UUID idem = UUID.randomUUID();
        Envelope<String> first = cp.request("CREATE_BOOKING", "rs.booking.response.v1", "body",
                Instant.parse("2026-12-01T03:00:45Z"), trace, idem);

        Envelope<String> second = cp.resend(first);

        assertThat(second.messageId()).isNotEqualTo(first.messageId());
        assertThat(second.attempt()).isEqualTo(2);
        assertThat(second.correlationId()).isEqualTo(first.correlationId());
        assertThat(second.traceId()).isEqualTo(trace);
        assertThat(second.idempotencyKey()).isEqualTo(idem);
        assertThat(second.deadline()).isEqualTo(first.deadline());
        assertThat(second.payload()).isEqualTo(first.payload());
    }

    @Test
    void responseCopiesCorrelationAndPointsAtTheAttempt() {
        Envelope<String> req = cp.request("CREATE_BOOKING", "rs.booking.response.v1", "body",
                Instant.parse("2026-12-01T03:00:45Z"), null, UUID.randomUUID());

        Envelope<String> res = pp.response(req, EnvelopeFactory.resultTypeOf(req.type()), EnvelopeStatus.OK, "ok");

        assertThat(res.type()).isEqualTo("CREATE_BOOKING_RESULT");
        assertThat(res.correlationId()).isEqualTo(req.correlationId());
        assertThat(res.traceId()).isEqualTo(req.traceId());
        assertThat(res.causationId()).isEqualTo(req.messageId());
        assertThat(res.source()).isEqualTo("PP");
        assertThat(EnvelopeValidator.problems(res, MessageKind.RESPONSE)).isEmpty();
    }

    @Test
    void resultTypeNamesConvertBothWays() {
        assertThat(EnvelopeFactory.requestTypeOf("GET_MEMBERSHIP_RESULT")).isEqualTo("GET_MEMBERSHIP");
        assertThat(EnvelopeFactory.resultTypeOf("GET_MEMBERSHIP")).isEqualTo("GET_MEMBERSHIP_RESULT");
    }
}
