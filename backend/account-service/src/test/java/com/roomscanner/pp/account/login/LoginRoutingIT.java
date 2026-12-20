package com.roomscanner.pp.account.login;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.pp.account.registration.LocalRegistration;
import com.roomscanner.pp.account.registration.RegistrationService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class LoginRoutingIT {

    @Container
    @SuppressWarnings("resource") // Testcontainers owns the lifecycle.
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @Container
    @SuppressWarnings("resource") // Testcontainers owns the lifecycle.
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withCommand("redis-server", "--requirepass", "test").withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("ACCOUNT_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("ACCOUNT_DB_USER", POSTGRES::getUsername);
        registry.add("ACCOUNT_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.username", () -> "default");
    }

    @Autowired
    RegistrationService registration;

    @Autowired
    LoginDirectory directory;

    @Autowired
    LoginRouting routing;

    @Autowired
    StringRedisTemplate redis;

    @ParameterizedTest
    @CsvSource({"' HOTEL@EXAMPLE.COM ', +6501234567, 0", "' ALPHA@EXAMPLE.COM ', +6501234568, 1"})
    void emailAndPhoneUseTheLocationRecordedByRegistration(String email, String phone, int shardNo) {
        var pending = registration.register(new LocalRegistration(email, phone, "VN", "Room Co", "12 Main St",
                "Provider42!", "Provider42!"));
        var expected = new LoginLocation(pending.providerId(), shardNo);

        assertThat(directory.find(LocalLoginIdentifier.parse(email).orElseThrow())).contains(expected);
        assertThat(directory.find(LocalLoginIdentifier.parse(" " + phone + " ").orElseThrow())).contains(expected);
    }

    @Test
    void refillsBothIdentifiersOnCacheMissAndToleratesInvalidCacheValues() {
        String email = "cache@example.com";
        String phone = "+6501234569";
        String emailKey = "shard:email:" + email;
        String phoneKey = "shard:phone:" + phone;
        var pending = registration.register(new LocalRegistration(email, phone, "VN", "Room Co", "12 Main St",
                "Provider42!", "Provider42!"));
        var expected = new LoginLocation(pending.providerId(), pending.shardNo());

        assertThat(routing.resolve(email).orElseThrow().cached()).isFalse();
        assertThat(routing.resolve(phone).orElseThrow().cached()).isFalse();
        assertThat(redis.getExpire(emailKey, TimeUnit.SECONDS)).isBetween(1L, 300L);
        assertThat(redis.getExpire(phoneKey, TimeUnit.SECONDS)).isBetween(1L, 300L);
        for (String input : new String[] {" CACHE@EXAMPLE.COM ", " " + phone + " "}) {
            var target = routing.resolve(input).orElseThrow();
            assertThat(target.cached()).isTrue();
            assertThat(target.location()).isEqualTo(expected);
        }

        redis.opsForValue().set(emailKey, pending.providerId() + ":9");
        redis.delete(phoneKey);
        for (String input : new String[] {email, phone}) {
            var target = routing.resolve(input).orElseThrow();
            assertThat(target.cached()).isFalse();
            assertThat(target.location()).isEqualTo(expected);
        }
    }

    @Test
    void returnsEmptyWhenTheGlobalDirectoryHasNoMapping() {
        assertThat(directory.find(LocalLoginIdentifier.parse("missing@example.com").orElseThrow())).isEmpty();
    }
}
