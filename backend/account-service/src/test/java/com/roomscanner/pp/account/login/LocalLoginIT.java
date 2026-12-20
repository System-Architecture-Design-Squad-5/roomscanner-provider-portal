package com.roomscanner.pp.account.login;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.pp.account.activation.ActivationService;
import com.roomscanner.pp.account.identity.AccountShard;
import com.roomscanner.pp.account.registration.LocalRegistration;
import com.roomscanner.pp.account.registration.RegistrationService;
import com.roomscanner.pp.account.registration.RegistrationService.PendingRegistration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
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
class LocalLoginIT {

    private static final String PASSWORD = "Provider42! ";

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

    @Autowired
    ActivationService activation;

    @Autowired
    LocalPasswordVerifier verifier;

    @Autowired
    JdbcTemplate jdbc;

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
        assertThat(routing.resolve("missing@example.com")).isEmpty();
        assertThat(redis.hasKey("shard:email:missing@example.com")).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"activated-east@example.com, +6501234570, 0", "activated-west@example.com, +6501234571, 1"})
    void bothIdentifiersVerifyTheSameAccountOnlyAfterActivation(String email, String phone, int shardNo) {
        var pending = register(email, phone, PASSWORD);
        var emailTarget = routing.resolve(email).orElseThrow();
        var phoneTarget = routing.resolve(phone).orElseThrow();
        var expected = new LoginLocation(pending.providerId(), shardNo);
        assertThat(emailTarget.location()).isEqualTo(expected);
        assertThat(phoneTarget.location()).isEqualTo(expected);
        assertThat(verifier.matches(emailTarget, PASSWORD)).isFalse();
        assertThat(verifier.matches(phoneTarget, PASSWORD)).isFalse();
        assertThat(activation.confirm(shardNo, pending.activationToken())).isTrue();

        // The warm cache contains only locations; activation must be read from the correct shard again.
        for (String input : new String[] {email, phone}) {
            var target = routing.resolve(input).orElseThrow();
            assertThat(target.cached()).isTrue();
            assertThat(target.location()).isEqualTo(expected);
            assertThat(verifier.matches(target, PASSWORD)).isTrue();
            assertThat(verifier.matches(target, PASSWORD.strip())).isFalse();
        }
    }

    @Test
    void activatedAccountWithoutALocalPasswordCannotUsePasswordVerification() {
        String email = "login-google@example.com";
        var pending = register(email, "+6501234572", PASSWORD);
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isTrue();
        jdbc.update("UPDATE " + AccountShard.schemaName(pending.shardNo())
                + ".provider_account SET password_hash = NULL, google_subject = ? WHERE provider_id = ?",
                "test-google-subject", pending.providerId());

        assertThat(verifier.matches(routing.resolve(email).orElseThrow(), PASSWORD)).isFalse();
    }

    @Test
    void staleShardHintIsRejectedInsteadOfProbingAnotherShard() {
        String email = "login-stale@example.com";
        String key = "shard:email:" + email;
        var pending = register(email, "+6501234573", PASSWORD);
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isTrue();
        int wrongShard = 1 - pending.shardNo();
        redis.opsForValue().set(key, pending.providerId() + ":" + wrongShard);

        var stale = routing.resolve(email).orElseThrow();
        assertThat(stale.location().shardNo()).isEqualTo(wrongShard);
        assertThat(verifier.matches(stale, PASSWORD)).isFalse();
        assertThat(redis.hasKey(key)).isFalse();
        var refreshed = routing.resolve(email).orElseThrow();
        assertThat(refreshed.cached()).isFalse();
        assertThat(verifier.matches(refreshed, PASSWORD)).isTrue();
    }

    @Test
    void cachedAccountMustStillOwnTheSuppliedIdentifier() {
        String email = "login-owner@example.com";
        String key = "shard:email:" + email;
        String otherPassword = "OtherPass42!";
        var owner = register(email, "+6501234574", PASSWORD);
        var other = register("login-other@example.com", "+6501234575", otherPassword);
        assertThat(other.shardNo()).isEqualTo(owner.shardNo());
        assertThat(activation.confirm(other.shardNo(), other.activationToken())).isTrue();
        redis.opsForValue().set(key, other.providerId() + ":" + other.shardNo());

        assertThat(verifier.matches(routing.resolve(email).orElseThrow(), otherPassword)).isFalse();
        assertThat(redis.hasKey(key)).isFalse();
    }

    private PendingRegistration register(String email, String phone, String password) {
        return registration.register(new LocalRegistration(email, phone, "VN", "Room Co", "12 Main St",
                password, password));
    }
}
