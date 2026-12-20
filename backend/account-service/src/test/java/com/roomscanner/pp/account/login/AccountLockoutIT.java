package com.roomscanner.pp.account.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.roomscanner.pp.account.AuthRedisTestContainer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class AccountLockoutIT {

    @Container
    @SuppressWarnings("resource") // Testcontainers owns the lifecycle.
    static final GenericContainer<?> REDIS = AuthRedisTestContainer.create();

    private static final List<LettuceConnectionFactory> CONNECTIONS = new ArrayList<>();
    private static AccountLockout first;
    private static AccountLockout second;
    private static StringRedisTemplate admin;

    @BeforeAll
    static void connect() {
        first = new AccountLockout(connectAs("account-service", AuthRedisTestContainer.ACCOUNT_PASSWORD));
        second = new AccountLockout(connectAs("account-service", AuthRedisTestContainer.ACCOUNT_PASSWORD));
        admin = connectAs("admin", AuthRedisTestContainer.ADMIN_PASSWORD);
    }

    @AfterAll
    static void closeConnections() {
        CONNECTIONS.forEach(LettuceConnectionFactory::destroy);
    }

    @Test
    void locksOnTheFifthRecentFailureAcrossClientsAndLeavesOtherAccountsAlone() {
        UUID provider = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        for (int i = 0; i < 4; i++) {
            assertThat((i % 2 == 0 ? first : second).recordFailure(provider)).isFalse();
        }
        assertThat(second.recordFailure(other)).isFalse();
        assertThat(first.isLocked(provider)).isFalse();
        assertThat(first.recordFailure(provider)).isTrue();
        assertThat(second.isLocked(provider)).isTrue();
        assertThat(first.isLocked(other)).isFalse();

        String lock = key(provider, "locked");
        long remaining = admin.getExpire(lock, TimeUnit.MILLISECONDS);
        assertThat(remaining).isBetween(895_000L, 900_000L);
        assertThat(second.recordFailure(provider)).isTrue();
        assertThat(admin.getExpire(lock, TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(remaining);
        assertThat(admin.hasKey(key(provider, "failures"))).isFalse();
    }

    @Test
    void failuresAgeOutOfTheRollingWindow() {
        UUID provider = UUID.randomUUID();
        String failures = key(provider, "failures");
        long now = Instant.now().toEpochMilli();
        admin.opsForZSet().add(failures, "expired", now - 90_000);
        for (int i = 0; i < 3; i++) {
            admin.opsForZSet().add(failures, "recent-" + i, now - 20_000);
        }

        assertThat(first.recordFailure(provider)).isFalse();
        assertThat(admin.opsForZSet().score(failures, "expired")).isNull();
        assertThat(admin.opsForZSet().zCard(failures)).isEqualTo(4L);
        assertThat(admin.getExpire(failures, TimeUnit.MILLISECONDS)).isBetween(55_000L, 60_000L);
        assertThat(second.recordFailure(provider)).isTrue();
    }

    @Test
    void expiryAndCommittedPasswordResetBothAllowANewWindow() {
        UUID provider = UUID.randomUUID();
        for (int i = 0; i < 5; i++) {
            first.recordFailure(provider);
        }
        assertThat(second.isLocked(provider)).isTrue();
        // Assert the real policy TTL in the threshold test; shorten it here to exercise Redis expiry.
        admin.expire(key(provider, "locked"), Duration.ofMillis(50));
        await().atMost(Duration.ofSeconds(3)).until(() -> !second.isLocked(provider));
        assertThat(second.recordFailure(provider)).isFalse();
        first.clearAfterPasswordReset(provider);
        assertThat(admin.hasKey(key(provider, "failures"))).isFalse();
        for (int i = 0; i < 5; i++) {
            second.recordFailure(provider);
        }
        first.clearAfterPasswordReset(provider);
        assertThat(second.isLocked(provider)).isFalse();
        assertThat(second.recordFailure(provider)).isFalse();
    }

    @Test
    void concurrentFailuresCannotSkipTheThreshold() throws Exception {
        UUID provider = UUID.randomUUID();
        var start = new CountDownLatch(1);
        try (var threads = Executors.newFixedThreadPool(8)) {
            var results = new ArrayList<Future<Boolean>>();
            try {
                for (int i = 0; i < 8; i++) {
                    var client = i % 2 == 0 ? first : second;
                    results.add(threads.submit(() -> {
                        start.await();
                        return client.recordFailure(provider);
                    }));
                }
            } finally {
                start.countDown();
            }
            var responses = new ArrayList<Boolean>();
            for (var result : results) {
                responses.add(result.get(10, TimeUnit.SECONDS));
            }
            assertThat(responses).containsExactlyInAnyOrder(false, false, false, false, true, true, true, true);
        }
        assertThat(second.isLocked(provider)).isTrue();
    }

    private static StringRedisTemplate connectAs(String username, String password) {
        var config = new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379));
        config.setUsername(username);
        config.setPassword(password);
        var connections = new LettuceConnectionFactory(config);
        connections.afterPropertiesSet();
        CONNECTIONS.add(connections);
        return new StringRedisTemplate(connections);
    }

    private static String key(UUID provider, String suffix) {
        return "lockout:{" + provider + "}:" + suffix;
    }
}
