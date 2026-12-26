package com.roomscanner.pp.booking.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.booking.application.dto.BookingCommands;
import com.roomscanner.pp.booking.application.dto.BookingDecisions;
import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.support.MutableClock;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import com.roomscanner.pp.common.types.PaymentGateway;
import com.roomscanner.pp.common.types.PaymentMode;
import com.roomscanner.pp.common.types.PaymentState;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/**
 * The outbox relay against a real Kafka broker (#266): events arrive keyed by booking, in sequence order, in the
 * standard envelope; while the broker is unreachable nothing is lost or reordered, and the relay catches up once
 * it is back (PP-04 "Publishing").
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class OutboxKafkaIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.8.0");

    static final Instant BOOKED_AT = Instant.parse("2027-04-01T03:00:00Z");
    static final MutableClock CLOCK = new MutableClock(BOOKED_AT);
    static final String CP = "rs.booking.events.v1";
    static final String INTERNAL = "pp.booking.events.v1";

    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry registry) {
        registry.add("BOOKING_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("BOOKING_DB_USER", POSTGRES::getUsername);
        registry.add("BOOKING_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("pp.kafka.squad.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("pp.kafka.squad.properties.max.block.ms", () -> "3000");
        registry.add("pp.booking.outbox.send-timeout", () -> "3s");
    }

    @BeforeAll
    static void topics() throws Exception {
        try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(CP, 3, (short) 1), new NewTopic(INTERNAL, 3, (short) 1)))
                    .all().get();
        }
    }

    @TestConfiguration
    static class TestClock {
        @Bean
        @Primary
        MutableClock testClock() {
            return CLOCK;
        }
    }

    @Autowired
    BookingService bookings;
    @Autowired
    CancellationService cancellations;
    @Autowired
    QuoteHoldService holds;
    @Autowired
    CatalogueReplicaService replicas;
    @Autowired
    OutboxRelay relay;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ObjectMapper mapper;

    @Test
    void eventsReachKafkaKeyedByBookingInOrderAndSurviveABrokerOutage() throws Exception {
        UUID[] providerAndRoom = room();
        BookingCommands.Created first = book(providerAndRoom[1], "cust-1");
        assertThat(relay.relay("shard_vn")).isEqualTo(1);

        // Kafka goes away: the cancellation still commits, and its events wait in the outbox.
        KAFKA.getDockerClient().pauseContainerCmd(KAFKA.getContainerId()).exec();
        try {
            cancellations.cancelByCustomer(new BookingDecisions.CustomerCancel("CP", first.bookingId(), "cust-1",
                    "Change of travel plans"));
            assertThat(relay.relay("shard_vn")).isZero();
            assertThat(jdbc.queryForObject("select count(*) from shard_vn.outbox_event where published_at is null "
                    + "and attempts = 1 and last_error is not null", Integer.class)).isEqualTo(1);
        } finally {
            KAFKA.getDockerClient().unpauseContainerCmd(KAFKA.getContainerId()).exec();
        }

        // Back: the relay catches up from where it stopped.
        int sent = 0;
        for (int poll = 0; poll < 10 && sent < 2; poll++) {
            sent += relay.relay("shard_vn");
        }
        assertThat(sent).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from shard_vn.outbox_event where published_at is null",
                Integer.class)).isZero();

        String key = first.bookingId().toString();
        List<ConsumerRecord<String, String>> internal = read(INTERNAL, 2);
        List<ConsumerRecord<String, String>> cp = read(CP, 1);
        assertThat(internal).allMatch(r -> r.key().equals(key));
        assertThat(internal.stream().map(ConsumerRecord::partition).distinct()).hasSize(1);
        assertThat(internal).extracting(r -> json(r).path("payload").path("sequence").asInt())
                .containsExactly(1, 2);
        assertThat(internal).extracting(r -> json(r).path("type").asText())
                .containsExactly("BOOKING_CREATED", "BOOKING_CANCELLED");

        assertThat(cp).hasSize(1);
        ConsumerRecord<String, String> cancelled = cp.get(0);
        JsonNode envelope = json(cancelled);
        assertThat(cancelled.key()).isEqualTo(key);
        assertThat(envelope.path("correlationId").asText()).isEqualTo(key);
        assertThat(envelope.path("source").asText()).isEqualTo("PP");
        assertThat(envelope.path("type").asText()).isEqualTo("BOOKING_CANCELLED");
        assertThat(envelope.path("payload").path("eventType").asText()).isEqualTo("BOOKING_CANCELLED");
        assertThat(envelope.path("payload").path("sequence").asInt()).isEqualTo(2);
    }

    private JsonNode json(ConsumerRecord<String, String> record) {
        try {
            return mapper.readTree(record.value());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** At least {@code count} records from the topic; an event sent twice (at least once) may appear twice. */
    private List<ConsumerRecord<String, String>> read(String topic, int count) {
        Map<String, Object> config = Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        List<ConsumerRecord<String, String>> records = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config, new StringDeserializer(),
                new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            long deadline = System.currentTimeMillis() + 20_000;
            while (records.size() < count && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(records::add);
            }
            consumer.poll(Duration.ofMillis(1000)).forEach(records::add);           // any repeats
        }
        // a repeat of the same event (same eventId) counts once, as CP de-duplicates on it
        List<String> seen = new ArrayList<>();
        return records.stream().filter(r -> {
            String id = json(r).path("payload").path("eventId").asText(json(r).path("messageId").asText());
            String dedupe = json(r).path("type").asText() + json(r).path("payload").path("sequence").asText() + id;
            return !seen.contains(dedupe) && seen.add(dedupe);
        }).toList();
    }

    /** {provider, room}: a 5-unit room at a branch in Vietnam. */
    private UUID[] room() {
        CatalogueEvents.Branch branch = new CatalogueEvents.Branch(UUID.randomUUID(), UUID.randomUUID(),
                "Riverside Homestay", "1 Main Street", "Hoi An", "VN", "Asia/Ho_Chi_Minh", "+842353861234",
                LocalTime.of(14, 0), LocalTime.of(12, 0));
        CatalogueEvents.Room room = new CatalogueEvents.Room(UUID.randomUUID(), branch.branchId(), "VN",
                "Deluxe Double", 2, 5, Money.usd(2500));
        replicas.applyBranch(branch);
        replicas.applyRoom(room, false);
        return new UUID[] {branch.providerId(), room.roomId()};
    }

    private BookingCommands.Created book(UUID roomId, String customerId) {
        CLOCK.set(BOOKED_AT);
        LocalDate checkIn = LocalDate.parse("2027-04-10");
        QuoteHolds.Membership standard = new QuoteHolds.Membership(MembershipTier.STANDARD, MembershipStatus.NONE,
                null);
        QuoteHolds.Held quote = holds.placeHold(new QuoteHolds.Place(QuoteHoldService.quoteIdFor("CP",
                UUID.randomUUID()), "CP", customerId, roomId, checkIn, checkIn.plusDays(2), 1, 2, 0,
                PaymentMode.ESCROW, standard, Money.usd(2500), null, "acct_test"));
        String ref = quote.quoteId().toString();
        return bookings.createBooking(new BookingCommands.Create("CP", quote.quoteId(),
                new BookingCommands.Customer(customerId, "tim@example.com", "+84901234567", "VN"), standard, roomId,
                checkIn, checkIn.plusDays(2), 1, 2, 0, new BookingCommands.Payment(PaymentMode.ESCROW,
                        PaymentGateway.STRIPE_SANDBOX, "order-" + ref, "pi_" + ref, "ch_" + ref,
                        PaymentState.CAPTURED_HELD, quote.total(), BOOKED_AT), null));
    }
}
