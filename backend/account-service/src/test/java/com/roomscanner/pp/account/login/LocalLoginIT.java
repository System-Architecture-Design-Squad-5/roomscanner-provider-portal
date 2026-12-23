package com.roomscanner.pp.account.login;

import static com.roomscanner.pp.account.login.LocalAuthentication.Rejection.ACCOUNT_LOCKED;
import static com.roomscanner.pp.account.login.LocalAuthentication.Rejection.INVALID_CREDENTIALS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.roomscanner.pp.account.AuthRedisTestContainer;
import com.roomscanner.pp.account.activation.ActivationService;
import com.roomscanner.pp.account.identity.AccountShard;
import com.roomscanner.pp.account.registration.LocalRegistration;
import com.roomscanner.pp.account.registration.RegistrationService;
import com.roomscanner.pp.account.registration.RegistrationService.PendingRegistration;
import java.time.Duration;
import java.util.List;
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
import org.springframework.transaction.annotation.Transactional;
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
    static final GenericContainer<?> REDIS = AuthRedisTestContainer.create();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("ACCOUNT_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("ACCOUNT_DB_USER", POSTGRES::getUsername);
        registry.add("ACCOUNT_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> AuthRedisTestContainer.ACCOUNT_PASSWORD);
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
    LocalAuthentication authentication;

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
        assertThat(authentication.authenticate("missing@example.com", PASSWORD)).isEqualTo(INVALID_CREDENTIALS);
        assertThat(redis.hasKey("shard:email:missing@example.com")).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"activated-east@example.com, +6501234570, 0", "activated-west@example.com, +6501234571, 1"})
    void bothIdentifiersAuthenticateTheSameAccountOnlyAfterActivation(String email, String phone, int shardNo) {
        var pending = register(email, phone, PASSWORD);
        assertThat(authentication.authenticate(email, PASSWORD)).isEqualTo(INVALID_CREDENTIALS);
        assertThat(authentication.authenticate(phone, PASSWORD)).isEqualTo(INVALID_CREDENTIALS);
        assertThat(activation.confirm(shardNo, pending.activationToken())).isTrue();

        // The warm cache contains only locations; activation must be read from the correct shard again.
        var expected = new LocalAuthentication.Principal(pending.providerId(), shardNo);
        for (String input : new String[] {email, phone}) {
            assertThat(routing.resolve(input).orElseThrow().cached()).isTrue();
            assertThat(authentication.authenticate(input, PASSWORD)).isEqualTo(expected);
            assertThat(authentication.authenticate(input, PASSWORD.strip())).isEqualTo(INVALID_CREDENTIALS);
        }
    }

    @Test
    @Transactional
    void coldLoginUsesTheRecordedShardEvenWhenThePlacementShardIsUnavailable() {
        String email = "moved-account@example.com";
        String phone = "+6501234578";
        var pending = register(email, phone, PASSWORD);
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isTrue();
        int recordedShard = 1 - pending.shardNo();
        String originalSchema = AccountShard.schemaName(pending.shardNo());
        String recordedSchema = AccountShard.schemaName(recordedShard);
        jdbc.update("""
                INSERT INTO %s.provider_account
                    (provider_id, email, phone, country_of_residence, company_name, address, activated, password_hash)
                SELECT provider_id, email, phone, country_of_residence, company_name, address, activated, password_hash
                FROM %s.provider_account WHERE provider_id = ?
                """.formatted(recordedSchema, originalSchema), pending.providerId());
        assertThat(jdbc.update("UPDATE global.shard_directory SET shard_no = ? WHERE provider_id = ?",
                recordedShard, pending.providerId())).isEqualTo(2);
        // The test transaction restores the table. An accidental probe fails rather than returning an empty row.
        jdbc.execute("ALTER TABLE " + originalSchema + ".provider_account RENAME TO unavailable_account");

        String emailKey = "shard:email:" + email;
        String phoneKey = "shard:phone:" + phone;
        try {
            assertThat(redis.hasKey(emailKey)).isFalse();
            assertThat(redis.hasKey(phoneKey)).isFalse();
            var expected = new LocalAuthentication.Principal(pending.providerId(), recordedShard);
            assertThat(authentication.authenticate(" MOVED-ACCOUNT@EXAMPLE.COM ", PASSWORD)).isEqualTo(expected);
            assertThat(authentication.authenticate(" " + phone + " ", PASSWORD)).isEqualTo(expected);
            assertThat(redis.opsForValue().get(emailKey)).isEqualTo(pending.providerId() + ":" + recordedShard);
            assertThat(redis.opsForValue().get(phoneKey)).isEqualTo(pending.providerId() + ":" + recordedShard);
        } finally {
            redis.delete(List.of(emailKey, phoneKey));
        }
    }

    @Test
    void mixedIdentifiersLockTheSameProviderUntilExpiryAndLeaveOtherProvidersAlone() {
        String email = "mixed-lockout@example.com";
        String phone = "+6501234576";
        String otherEmail = "other-lockout@example.com";
        var pending = register(email, phone, PASSWORD);
        var other = register(otherEmail, "+6501234577", PASSWORD);
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isTrue();
        assertThat(activation.confirm(other.shardNo(), other.activationToken())).isTrue();
        var principal = new LocalAuthentication.Principal(pending.providerId(), pending.shardNo());

        for (String input : new String[] {" MIXED-LOCKOUT@EXAMPLE.COM ", " " + phone + " ", email, phone}) {
            assertThat(authentication.authenticate(input, "Wrong password")).isEqualTo(INVALID_CREDENTIALS);
        }
        assertThat(authentication.authenticate(otherEmail, "Wrong password")).isEqualTo(INVALID_CREDENTIALS);
        assertThat(authentication.authenticate(phone, PASSWORD)).isEqualTo(principal);
        assertThat(authentication.authenticate(email, "Wrong password")).isEqualTo(ACCOUNT_LOCKED);
        assertThat(authentication.authenticate(email, PASSWORD)).isEqualTo(ACCOUNT_LOCKED);
        assertThat(authentication.authenticate(phone, PASSWORD)).isEqualTo(ACCOUNT_LOCKED);
        assertThat(authentication.authenticate(otherEmail, PASSWORD))
                .isEqualTo(new LocalAuthentication.Principal(other.providerId(), other.shardNo()));

        // Check the configured TTL, then shorten this disposable lock to exercise recovery.
        String lock = "lockout:{" + pending.providerId() + "}:locked";
        assertThat(redis.getExpire(lock, TimeUnit.MILLISECONDS)).isBetween(890_000L, 900_000L);
        assertThat(redis.expire(lock, Duration.ofMillis(100))).isTrue();
        await().atMost(Duration.ofSeconds(3)).until(() -> !redis.hasKey(lock));
        assertThat(authentication.authenticate(email, PASSWORD)).isEqualTo(principal);
        assertThat(authentication.authenticate(phone, PASSWORD)).isEqualTo(principal);
    }

    @Test
    void activatedAccountWithoutALocalPasswordCannotUsePasswordVerification() {
        String email = "login-google@example.com";
        var pending = register(email, "+6501234572", PASSWORD);
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isTrue();
        jdbc.update("UPDATE " + AccountShard.schemaName(pending.shardNo())
                + ".provider_account SET password_hash = NULL, google_subject = ? WHERE provider_id = ?",
                "test-google-subject", pending.providerId());

        assertThat(authentication.authenticate(email, PASSWORD)).isEqualTo(INVALID_CREDENTIALS);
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
        assertThat(authentication.authenticate(email, PASSWORD)).isEqualTo(INVALID_CREDENTIALS);
        assertThat(redis.hasKey(key)).isFalse();
        assertThat(authentication.authenticate(email, PASSWORD))
                .isEqualTo(new LocalAuthentication.Principal(pending.providerId(), pending.shardNo()));
    }

    @Test
    void rejectingAnOldRouteDoesNotEvictAConcurrentRefill() {
        String email = "login-refill@example.com";
        String key = "shard:email:" + email;
        var pending = register(email, "+6501234579", PASSWORD);
        redis.opsForValue().set(key, pending.providerId() + ":" + (1 - pending.shardNo()));
        var stale = routing.resolve(email).orElseThrow();
        assertThat(stale.cached()).isTrue();

        String fresh = pending.providerId() + ":" + pending.shardNo();
        redis.opsForValue().set(key, fresh, Duration.ofMinutes(5));
        routing.invalidateCached(stale);

        assertThat(redis.opsForValue().get(key)).isEqualTo(fresh);
        assertThat(redis.getExpire(key, TimeUnit.SECONDS)).isBetween(1L, 300L);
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

        assertThat(authentication.authenticate(email, otherPassword)).isEqualTo(INVALID_CREDENTIALS);
        assertThat(redis.hasKey(key)).isFalse();
        assertThat(redis.hasKey("lockout:{" + other.providerId() + "}:failures")).isFalse();
    }

    private PendingRegistration register(String email, String phone, String password) {
        return registration.register(new LocalRegistration(email, phone, "VN", "Room Co", "12 Main St",
                password, password));
    }
}
