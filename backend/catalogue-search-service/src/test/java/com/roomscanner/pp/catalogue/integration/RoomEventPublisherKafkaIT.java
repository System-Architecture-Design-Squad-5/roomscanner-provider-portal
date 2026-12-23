package com.roomscanner.pp.catalogue.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.catalogue.domain.Amenity;
import com.roomscanner.pp.catalogue.domain.RoomType;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeValidator;
import com.roomscanner.pp.common.kafka.envelope.MessageKind;
import com.roomscanner.pp.common.money.Money;
import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/**
 * With a real broker: branch and room events reach {@code pp.room.events.v1} as valid envelopes, keyed by the
 * branch ID so a branch and its rooms share a partition, with the full state as payload.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class RoomEventPublisherKafkaIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.8.0");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("CATALOGUE_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("CATALOGUE_DB_USER", POSTGRES::getUsername);
        registry.add("CATALOGUE_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("pp.kafka.squad.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @BeforeAll
    static void topic() throws Exception {
        try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(RoomEvents.TOPIC, 3, (short) 1))).all().get(30, TimeUnit.SECONDS);
        }
    }

    @Autowired
    RoomEventPublisher publisher;

    @Autowired
    EnvelopeJson json;

    @Test
    void branchAndRoomEventsArriveInOrderOnTheBranchKey() throws Exception {
        UUID provider = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID roomId = UUID.randomUUID();
        publisher.branchCreated(new RoomEvents.BranchPayload(branchId, provider, "Hoi An Riverside",
                "12 Nguyen Phuc Chu", "Hoi An", "VN", "Asia/Ho_Chi_Minh", "+84901234567", LocalTime.of(14, 0),
                LocalTime.of(12, 0)));
        publisher.roomCreated(new RoomEvents.RoomPayload(roomId, branchId, provider, "VN", "Deluxe Double",
                RoomType.DOUBLE_BED, 2, 5, Money.usd(4500), List.of(Amenity.FREE_WIFI)));

        List<ConsumerRecord<String, String>> records = readAll(2);

        assertThat(records).extracting(ConsumerRecord::key).containsOnly(branchId.toString());
        assertThat(records).extracting(ConsumerRecord::partition).containsOnly(records.get(0).partition());

        Envelope<JsonNode> branch = json.read(records.get(0).value());
        assertThat(EnvelopeValidator.problems(branch, MessageKind.EVENT)).isEmpty();
        assertThat(branch.type()).isEqualTo("BRANCH_CREATED");
        assertThat(branch.source()).isEqualTo("PP");
        assertThat(branch.correlationId()).isEqualTo(branchId);
        assertThat(branch.payload().path("checkInTime").asText()).isEqualTo("14:00");
        assertThat(branch.payload().path("timeZone").asText()).isEqualTo("Asia/Ho_Chi_Minh");

        Envelope<JsonNode> room = json.read(records.get(1).value());
        assertThat(EnvelopeValidator.problems(room, MessageKind.EVENT)).isEmpty();
        assertThat(room.type()).isEqualTo("ROOM_CREATED");
        assertThat(room.correlationId()).isEqualTo(roomId);
        assertThat(room.payload().path("providerId").asText()).isEqualTo(provider.toString());
        assertThat(room.payload().path("country").asText()).isEqualTo("VN");
        assertThat(room.payload().path("pricePerNight").path("amountMinor").asLong()).isEqualTo(4500);
        assertThat(room.payload().path("amenities").get(0).asText()).isEqualTo("FREE_WIFI");
    }

    private static List<ConsumerRecord<String, String>> readAll(int expected) {
        List<ConsumerRecord<String, String>> records = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"), new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(RoomEvents.TOPIC));
            long deadline = System.currentTimeMillis() + 30_000;
            while (records.size() < expected && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(records::add);
            }
        }
        return records;
    }
}
