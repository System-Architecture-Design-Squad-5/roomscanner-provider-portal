package com.roomscanner.pp.catalogue.kafka;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/**
 * Contract check with a real broker: CP's {@code rs.search.request.v1} requests are answered on
 * {@code rs.search.response.v1} with the same {@code correlationId}, and a malformed message goes to the DLQ
 * without blocking the partition.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class SearchRequestListenerKafkaIT {

    private static final String REQUESTS = "rs.search.request.v1";
    private static final String RESPONSES = "rs.search.response.v1";
    private static final String DLQ = REQUESTS + ".dlq";

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.8.0");

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static final ObjectMapper JSON = new ObjectMapper();
    private static KafkaProducer<String, String> producer;
    private static KafkaConsumer<String, String> consumer;
    /** Everything read so far: one test may poll records another test is waiting for. */
    private static final List<ConsumerRecord<String, String>> SEEN = new CopyOnWriteArrayList<>();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("CATALOGUE_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("CATALOGUE_DB_USER", POSTGRES::getUsername);
        registry.add("CATALOGUE_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("pp.kafka.squad.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("pp.kafka.squad.auto-startup", () -> "true");
        registry.add("pp.kafka.squad.retry-backoff", () -> "50ms");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.username", () -> ""); // plain Redis without ACL users
        registry.add("spring.data.redis.password", () -> "");
    }

    @BeforeAll
    static void clients() throws Exception {
        try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(REQUESTS, 1, (short) 1), new NewTopic(RESPONSES, 1, (short) 1),
                    new NewTopic(DLQ, 1, (short) 1))).all().get(30, TimeUnit.SECONDS);
        }
        producer = new KafkaProducer<>(Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()),
                new StringSerializer(), new StringSerializer());
        consumer = new KafkaConsumer<>(Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-cp", ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"),
                new StringDeserializer(), new StringDeserializer());
        consumer.subscribe(List.of(RESPONSES, DLQ));
    }

    @AfterAll
    static void close() {
        producer.close();
        consumer.close();
    }

    @Test
    void searchProvidersIsAnsweredWithTheContractEnvelope() throws Exception {
        SentRequest request = request("SEARCH_PROVIDERS",
                Map.of("city", "Hoi An", "country", "VN", "q", "Single Bed Free WiFi Homestay", "limit", 10));

        JsonNode reply = awaitRecord(RESPONSES, r -> r.path("correlationId").asText().equals(request.correlationId()));

        assertThat(reply.path("type").asText()).isEqualTo("SEARCH_PROVIDERS_RESULT");
        assertThat(reply.path("status").asText()).isEqualTo("OK");
        assertThat(reply.path("source").asText()).isEqualTo("PP");
        assertThat(reply.path("causationId").asText()).isEqualTo(request.messageId());
        assertThat(reply.path("traceId").asText()).isEqualTo(request.traceId());
        assertThat(reply.path("payload").path("items").isArray()).isTrue();
        assertThat(reply.path("payload").path("pageInfo").path("limit").asInt()).isEqualTo(10);
        assertThat(reply.path("payload").path("pageInfo").path("hasMore").asBoolean()).isFalse();
        assertThat(reply.path("payload").path("appliedFilters").path("city").asText()).isEqualTo("Hoi An");
        assertThat(reply.path("payload").path("appliedFilters").path("matchMode").asText()).isEqualTo("ANY");
    }

    @Test
    void unknownRoomIsAnErrorReply() throws Exception {
        SentRequest request = request("GET_ROOM", Map.of("roomId", UUID.randomUUID().toString()));

        JsonNode reply = awaitRecord(RESPONSES, r -> r.path("correlationId").asText().equals(request.correlationId()));

        assertThat(reply.path("type").asText()).isEqualTo("GET_ROOM_RESULT");
        assertThat(reply.path("status").asText()).isEqualTo("ERROR");
        assertThat(reply.path("payload").path("error").path("code").asText()).isEqualTo("RESOURCE_NOT_FOUND");
        assertThat(reply.path("payload").path("error").path("httpStatus").asInt()).isEqualTo(404);
        assertThat(reply.path("payload").path("error").path("requestId").asText()).isEqualTo(request.messageId());
    }

    @Test
    void malformedMessageGoesToTheDlqAndTheNextRequestIsStillAnswered() throws Exception {
        String marker = "smoke-" + UUID.randomUUID();
        producer.send(new ProducerRecord<>(REQUESTS, "bad-key", "{not json " + marker)).get(10, TimeUnit.SECONDS);
        SentRequest next = request("SEARCH_PROVIDERS", Map.of("city", "Hoi An"));

        JsonNode dead = awaitRecord(DLQ, r -> r.path("originalEnvelope").asText().contains(marker));
        assertThat(dead.path("errorReason").asText()).isNotBlank();
        assertThat(dead.path("failedAt").asText()).isNotBlank();

        JsonNode reply = awaitRecord(RESPONSES, r -> r.path("correlationId").asText().equals(next.correlationId()));
        assertThat(reply.path("status").asText()).isEqualTo("OK");
    }

    private record SentRequest(String messageId, String correlationId, String traceId) {
    }

    /** Sends a CP request like the AsyncAPI examples, with a deadline in the future. */
    private static SentRequest request(String type, Map<String, Object> payload) throws Exception {
        String messageId = UUID.randomUUID().toString();
        String correlationId = UUID.randomUUID().toString();
        String traceId = UUID.randomUUID().toString();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Map<String, Object> envelope = Map.ofEntries(
                Map.entry("messageId", messageId), Map.entry("correlationId", correlationId),
                Map.entry("traceId", traceId), Map.entry("type", type), Map.entry("schemaVersion", "1.0"),
                Map.entry("source", "CP"), Map.entry("replyTo", RESPONSES), Map.entry("attempt", 1),
                Map.entry("deadline", now.plusSeconds(60).toString()), Map.entry("timestamp", now.toString()),
                Map.entry("payload", payload));
        producer.send(new ProducerRecord<>(REQUESTS, correlationId, JSON.writeValueAsString(envelope)))
                .get(10, TimeUnit.SECONDS);
        return new SentRequest(messageId, correlationId, traceId);
    }

    private static JsonNode awaitRecord(String topic, Predicate<JsonNode> match) throws Exception {
        long until = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        int checked = 0;
        while (System.nanoTime() < until) {
            for (; checked < SEEN.size(); checked++) {
                ConsumerRecord<String, String> record = SEEN.get(checked);
                if (record.topic().equals(topic)) {
                    JsonNode value = JSON.readTree(record.value());
                    if (match.test(value)) {
                        return value;
                    }
                }
            }
            consumer.poll(Duration.ofMillis(200)).forEach(SEEN::add);
        }
        throw new AssertionError("No matching record on " + topic + " within 30 s");
    }
}
