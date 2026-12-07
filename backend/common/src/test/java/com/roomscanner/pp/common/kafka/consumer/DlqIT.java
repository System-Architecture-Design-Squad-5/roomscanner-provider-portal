package com.roomscanner.pp.common.kafka.consumer;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.common.kafka.config.KafkaClusterConfig;
import com.roomscanner.pp.common.kafka.config.PpKafkaProperties;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.MessageListener;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/**
 * Against a real broker: a record that keeps failing is retried 3 times locally, lands in {@code <topic>.dlq}
 * as {@code { originalEnvelope, errorReason, failedAt }}, and the next record on the partition is processed.
 */
@Testcontainers
class DlqIT {

    private static final String TOPIC = "rs.search.request.v1";

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.8.0");

    private static PpKafkaProperties.Cluster cluster;

    @BeforeAll
    static void topics() throws Exception {
        cluster = new PpKafkaProperties().getSquad();
        cluster.setBootstrapServers(KAFKA.getBootstrapServers());
        cluster.setRetryBackoff(Duration.ofMillis(50));
        try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(TOPIC, 1, (short) 1), new NewTopic(TOPIC + ".dlq", 1, (short) 1)))
                    .all().get(30, TimeUnit.SECONDS);
        }
    }

    @Test
    void poisonRecordGoesToDlqAfterThreeRetriesAndDoesNotBlockThePartition() throws Exception {
        KafkaTemplate<String, String> template = new KafkaTemplate<>(KafkaClusterConfig.producerFactory(cluster, "squad"));
        ObjectMapper mapper = new ObjectMapper();
        DlqPublisher dlq = new DlqPublisher(template, mapper, Clock.systemUTC());

        AtomicInteger poisonAttempts = new AtomicInteger();
        List<String> processed = new CopyOnWriteArrayList<>();
        ConcurrentKafkaListenerContainerFactory<String, String> factory = KafkaClusterConfig.listenerFactory(cluster,
                KafkaClusterConfig.consumerFactory(cluster, "squad"), KafkaClusterConfig.errorHandler(cluster, dlq));
        ConcurrentMessageListenerContainer<String, String> container = factory.createContainer(TOPIC);
        container.getContainerProperties().setGroupId("pp-search-service");
        container.setupMessageListener((MessageListener<String, String>) record -> {
            if (record.value().startsWith("{not json")) {
                poisonAttempts.incrementAndGet();
                throw new IllegalArgumentException("malformed envelope JSON");
            }
            processed.add(record.value());
        });
        container.start();

        try {
            template.send(TOPIC, "key-1", "{not json").get(10, TimeUnit.SECONDS);
            template.send(TOPIC, "key-1", "{\"ok\":true}").get(10, TimeUnit.SECONDS);

            JsonNode dead = readOne(TOPIC + ".dlq", mapper);
            assertThat(dead.get("originalEnvelope").asText()).isEqualTo("{not json");
            assertThat(dead.get("errorReason").asText()).contains("malformed envelope JSON");
            assertThat(dead.get("failedAt").asText()).endsWith("Z");
            assertThat(poisonAttempts).hasValue(4); // first try + 3 local retries

            long until = System.currentTimeMillis() + 10_000;
            while (processed.isEmpty() && System.currentTimeMillis() < until) {
                Thread.sleep(100);
            }
            assertThat(processed).containsExactly("{\"ok\":true}");
        } finally {
            container.stop();
        }
    }

    private static JsonNode readOne(String topic, ObjectMapper mapper) throws Exception {
        Map<String, Object> props = KafkaClusterConfig.clientProperties(cluster, "squad");
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "dlq-reader");
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                org.apache.kafka.common.serialization.StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                org.apache.kafka.common.serialization.StringDeserializer.class);
        ConsumerFactory<String, String> cf = new DefaultKafkaConsumerFactory<>(props);
        try (Consumer<String, String> consumer = cf.createConsumer()) {
            consumer.subscribe(List.of(topic));
            long until = System.currentTimeMillis() + 20_000;
            while (System.currentTimeMillis() < until) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
                for (ConsumerRecord<String, String> r : records) {
                    assertThat(r.key()).isEqualTo("key-1");
                    return mapper.readTree(r.value());
                }
            }
        }
        throw new AssertionError("nothing arrived on " + topic);
    }
}
