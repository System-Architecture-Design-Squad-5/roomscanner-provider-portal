package com.roomscanner.pp.common.kafka.requestreply;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.roomscanner.pp.common.support.TestJson;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class RedisPendingStoreIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory connections;
    private static StringRedisTemplate redis;

    @BeforeAll
    static void connect() {
        connections = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connections.afterPropertiesSet();
        redis = new StringRedisTemplate(connections);
        redis.afterPropertiesSet();
    }

    @AfterAll
    static void disconnect() {
        connections.destroy();
    }

    @Test
    void storesAttemptsAndResultInOneExpiringHash() {
        RedisPendingStore store = new RedisPendingStore(redis, TestJson.envelopeJson().mapper(), Clock.systemUTC());
        UUID correlationId = UUID.randomUUID();
        UUID m1 = UUID.randomUUID();
        UUID m2 = UUID.randomUUID();
        PendingRequest request = new PendingRequest("PP", "GET_MEMBERSHIP", correlationId, "GET_MEMBERSHIP_RESULT", "CP",
                UUID.randomUUID(), null, Instant.now().plusSeconds(7),
                JsonNodeFactory.instance.objectNode().put("customerId", "c1"), "instance-a", Set.of(), null);
        String key = request.key();

        store.create(request);
        store.addSentMessage(key, m1);
        store.addSentMessage(key, m2);
        assertThat(store.findResult(key)).isEmpty();
        store.storeResult(key, "{\"status\":\"OK\"}");

        PendingRequest found = store.find(key).orElseThrow();
        assertThat(key).isEqualTo("pending:PP:GET_MEMBERSHIP:" + correlationId);
        assertThat(found.sentMessageIds()).containsExactlyInAnyOrder(m1, m2);
        assertThat(found.result()).isEqualTo("{\"status\":\"OK\"}");
        assertThat(found.originalPayload().get("customerId").asText()).isEqualTo("c1");
        assertThat(redis.getExpire(key)).isBetween(60L, 67L); // deadline + 60 s

        store.delete(key);
        assertThat(store.find(key)).isEmpty();
        store.storeResult(key, "{}"); // a late reply must not recreate the key
        assertThat(redis.hasKey(key)).isFalse();
    }
}
