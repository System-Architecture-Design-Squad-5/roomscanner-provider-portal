package com.roomscanner.pp.account.reset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.account.AuthRedisTestContainer;
import com.roomscanner.pp.account.activation.ActivationService;
import com.roomscanner.pp.account.activation.ActivationTokens;
import com.roomscanner.pp.account.identity.AccountShard;
import com.roomscanner.pp.account.identity.PasswordHashes;
import com.roomscanner.pp.account.login.AccountLockout;
import com.roomscanner.pp.common.error.ApiException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = "pp.password-reset.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class PasswordResetRepositoryIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @Container
    @SuppressWarnings("resource") // Testcontainers owns the lifecycle.
    static final GenericContainer<?> REDIS = AuthRedisTestContainer.create();

    @Container
    @SuppressWarnings("resource") // Testcontainers owns the lifecycle.
    static final GenericContainer<?> MAILPIT = new GenericContainer<>("axllent/mailpit:v1.21")
            .withExposedPorts(1025, 8025).waitingFor(Wait.forHttp("/api/v1/messages").forPort(8025));

    @DynamicPropertySource
    static void connections(DynamicPropertyRegistry registry) {
        registry.add("ACCOUNT_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("ACCOUNT_DB_USER", POSTGRES::getUsername);
        registry.add("ACCOUNT_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("AUTH_REDIS_HOST", REDIS::getHost);
        registry.add("AUTH_REDIS_PORT", () -> REDIS.getMappedPort(6379));
        registry.add("AUTH_REDIS_ACCOUNT_PASSWORD", () -> AuthRedisTestContainer.ACCOUNT_PASSWORD);
        registry.add("spring.mail.host", MAILPIT::getHost);
        registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));
    }

    @Autowired PasswordResetRepository resets;
    @Autowired ActivationService activation;
    @Autowired PasswordHashes hashes;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean AccountLockout lockout;
    @Autowired PasswordResetService.LockoutCleanup cleanup;
    @Autowired MockMvc mvc;

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void updatesTheRecordedShardOnceAndNeverStoresTheRawCredential(int shardNo) {
        var provider = provider(shardNo, true, hashes.hash("Original42!"), null);
        var reset = resets.issue(provider.email()).orElseThrow();
        assertThat(reset.shardNo()).isEqualTo(shardNo);
        assertThat(reset.email()).isEqualTo(provider.email());
        String stored = jdbc.queryForObject("SELECT token_hash FROM " + provider.schema()
                + ".provider_password_reset WHERE provider_id = ?", String.class, provider.id());
        assertThat(PasswordResetTokens.digest(reset.credential())).contains(stored);
        assertThat(stored).isNotEqualTo(reset.credential());
        assertThat(reset.toString()).doesNotContain(reset.credential(), reset.email());
        String newHash = hashes.hash("NewPassword42!");
        assertThat(resets.consume(1 - shardNo, reset.credential(), newHash)).isEmpty();
        assertThat(resets.consume(shardNo, reset.credential(), newHash)).contains(provider.id());
        assertThat(resets.consume(shardNo, reset.credential(), hashes.hash("Other42!"))).isEmpty();
        assertThat(hashes.matches("NewPassword42!", storedHash(provider))).isTrue();
        assertThat(hashes.matches("Original42!", storedHash(provider))).isFalse();
    }

    @Test
    void ineligibleAccountsAndActivationCredentialsCannotResetPasswords() {
        var pending = provider(0, false, hashes.hash("Original42!"), null);
        var google = provider(0, true, null, "google-test-subject");
        assertThat(resets.issue(pending.email())).isEmpty();
        assertThat(resets.issue(google.email())).isEmpty();
        assertThat(resets.issue("unknown@example.test")).isEmpty();
        var local = provider(0, true, hashes.hash("Original42!"), null);
        var reset = resets.issue(local.email()).orElseThrow();
        var activationToken = ActivationTokens.issue(Instant.now());
        jdbc.update("INSERT INTO shard_0.provider_activation_token (token_hash, provider_id, expires_at) VALUES (?, ?, ?)",
                activationToken.digest(), pending.id(), activationToken.expiresAt().atOffset(ZoneOffset.UTC));
        assertThat(activation.confirm(0, reset.credential())).isFalse();
        assertThat(resets.consume(0, activationToken.value(), hashes.hash("NewPassword42!"))).isEmpty();
        assertThat(activation.confirm(0, activationToken.value())).isTrue();
        assertThat(storedHash(google)).isNull();
    }

    @Test
    void cooldownDoesNotInvalidateExistingLinksAndExpiredLinksCannotChangeThePassword() {
        var provider = provider(0, true, hashes.hash("Original42!"), null);
        var reset = resets.issue(provider.email()).orElseThrow();
        assertThat(resets.issue(provider.email())).isEmpty();
        jdbc.update("""
                UPDATE shard_0.provider_password_reset SET issued_at = CURRENT_TIMESTAMP - INTERVAL '31 minutes',
                    expires_at = CURRENT_TIMESTAMP - INTERVAL '1 minute' WHERE provider_id = ?
                """, provider.id());
        assertThat(resets.consume(0, reset.credential(), hashes.hash("NewPassword42!"))).isEmpty();
        assertThat(hashes.matches("Original42!", storedHash(provider))).isTrue();
        assertThat(resets.issue(provider.email())).isPresent();
    }

    @Test
    void competingLinksCanChangeThePasswordOnlyOnce() throws Exception {
        var provider = provider(1, true, hashes.hash("Original42!"), null);
        var first = resets.issue(provider.email()).orElseThrow();
        jdbc.update("""
                UPDATE shard_1.provider_password_reset SET issued_at = CURRENT_TIMESTAMP - INTERVAL '2 minutes'
                WHERE provider_id = ?
                """, provider.id());
        var second = resets.issue(provider.email()).orElseThrow();
        String firstHash = hashes.hash("FirstPass42!");
        String secondHash = hashes.hash("SecondPass42!");
        var ready = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> consumeAfter(ready, first, firstHash));
            var b = pool.submit(() -> consumeAfter(ready, second, secondHash));
            ready.countDown();
            var firstResult = a.get(10, TimeUnit.SECONDS);
            var secondResult = b.get(10, TimeUnit.SECONDS);
            assertThat(firstResult.isPresent()).isNotEqualTo(secondResult.isPresent());
            assertThat(storedHash(provider)).isEqualTo(firstResult.isPresent() ? firstHash : secondHash);
        }
    }

    @Test
    void aFailedPasswordWriteRollsBackTokenConsumption() {
        var provider = provider(0, true, hashes.hash("Original42!"), null);
        var reset = resets.issue(provider.email()).orElseThrow();
        assertThatThrownBy(() -> resets.consume(0, reset.credential(), "x".repeat(256)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(hashes.matches("Original42!", storedHash(provider))).isTrue();
        assertThat(resets.consume(0, reset.credential(), hashes.hash("NewPassword42!"))).contains(provider.id());
    }

    @Test
    void requestReturnsNormallyForAnyAddressAndOnlyQueuesAnEligibleDelivery() {
        var local = provider(0, true, hashes.hash("Original42!"), null);
        var pending = provider(1, false, hashes.hash("Original42!"), null);
        List<PasswordResetRepository.Delivery> queued = new ArrayList<>();
        var service = new PasswordResetService(resets, hashes, queued::add, id -> { });
        service.request(null);
        service.request("unknown@example.test");
        service.request(pending.email());
        service.request(local.email().toUpperCase(java.util.Locale.ROOT));
        service.request(local.email());
        assertThat(queued).singleElement().extracting(PasswordResetRepository.Delivery::email).isEqualTo(local.email());
    }

    @Test
    void clearsOnlyAfterCommitAndNeverForInvalidOrReplayedLinks() {
        var local = provider(1, true, hashes.hash("Original42!"), null);
        var reset = resets.issue(local.email()).orElseThrow();
        List<UUID> cleared = new ArrayList<>();
        var service = new PasswordResetService(resets, hashes, ignored -> { }, id -> {
            assertThat(hashes.matches("NewPassword42!", storedHash(local))).isTrue();
            cleared.add(id);
        });
        assertThatThrownBy(() -> service.confirm(1, reset.credential(), "invalid", "invalid"))
                .isInstanceOf(ApiException.class);
        assertThat(service.confirm(0, reset.credential(), "NewPassword42!", "NewPassword42!"))
                .isEqualTo(PasswordResetService.Result.INVALID_LINK);
        assertThat(cleared).isEmpty();
        assertThat(service.confirm(1, reset.credential(), "NewPassword42!", "NewPassword42!"))
                .isEqualTo(PasswordResetService.Result.PASSWORD_CHANGED);
        assertThat(service.confirm(1, reset.credential(), "Other42!", "Other42!"))
                .isEqualTo(PasswordResetService.Result.INVALID_LINK);
        assertThat(cleared).containsExactly(local.id());
    }

    @Test
    void reportsUnconfirmedCleanupWithoutRollingBackOrRetryingTheCommittedChange() {
        var local = provider(0, true, hashes.hash("Original42!"), null);
        var reset = resets.issue(local.email()).orElseThrow();
        List<UUID> attempts = new ArrayList<>();
        var service = new PasswordResetService(resets, hashes, ignored -> { }, id -> {
            attempts.add(id);
            throw new DataAccessResourceFailureException("fixture cleanup unavailable");
        });
        assertThat(service.confirm(0, reset.credential(), "NewPassword42!", "NewPassword42!"))
                .isEqualTo(PasswordResetService.Result.PASSWORD_CHANGED_UNLOCK_UNCONFIRMED);
        assertThat(hashes.matches("NewPassword42!", storedHash(local))).isTrue();
        assertThat(service.confirm(0, reset.credential(), "NewPassword42!", "NewPassword42!"))
                .isEqualTo(PasswordResetService.Result.INVALID_LINK);
        assertThat(attempts).containsExactly(local.id());
    }

    @Test
    void resetWhileLockedClearsTheLockButAnInvalidOrReplayedLinkDoesNot() {
        var local = provider(1, true, hashes.hash("Original42!"), null);
        lockProvider(local.id());
        List<PasswordResetRepository.Delivery> queued = new ArrayList<>();
        var service = new PasswordResetService(resets, hashes, queued::add, cleanup);

        service.request(local.email());
        assertThat(queued).hasSize(1);
        var reset = queued.getFirst();
        assertThat(service.confirm(0, reset.credential(), "NewPassword42!", "NewPassword42!"))
                .isEqualTo(PasswordResetService.Result.INVALID_LINK);
        assertThat(lockout.isLocked(local.id())).isTrue();
        assertThat(service.confirm(1, reset.credential(), "NewPassword42!", "NewPassword42!"))
                .isEqualTo(PasswordResetService.Result.PASSWORD_CHANGED);
        assertThat(lockout.isLocked(local.id())).isFalse();

        lockProvider(local.id());
        assertThat(service.confirm(1, reset.credential(), "Other42!", "Other42!"))
                .isEqualTo(PasswordResetService.Result.INVALID_LINK);
        assertThat(lockout.isLocked(local.id())).isTrue();
        assertThat(hashes.matches("NewPassword42!", storedHash(local))).isTrue();
    }

    @Test
    void resetStartsAFreshFailureWindowEvenWhenTheAccountWasNotLocked() {
        var local = provider(0, true, hashes.hash("Original42!"), null);
        for (int i = 0; i < 4; i++) {
            assertThat(lockout.recordFailure(local.id())).isFalse();
        }
        var reset = resets.issue(local.email()).orElseThrow();
        var service = new PasswordResetService(resets, hashes, ignored -> { }, cleanup);

        assertThat(service.confirm(0, reset.credential(), "NewPassword42!", "NewPassword42!"))
                .isEqualTo(PasswordResetService.Result.PASSWORD_CHANGED);
        lockProvider(local.id());
    }

    @Test
    void redisRejectingCleanupLeavesTheNewPasswordCommittedAndTheLockInPlace() {
        var local = provider(0, true, hashes.hash("Original42!"), null);
        lockProvider(local.id());
        var reset = resets.issue(local.email()).orElseThrow();
        // The gateway Redis user cannot delete account lockout keys. Leave the account connection intact.
        var restricted = new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379));
        restricted.setUsername("api-gateway");
        restricted.setPassword(AuthRedisTestContainer.GATEWAY_PASSWORD);
        var connection = new LettuceConnectionFactory(restricted);
        connection.afterPropertiesSet();
        try {
            var restrictedLockout = new AccountLockout(new StringRedisTemplate(connection));
            var restrictedCleanup = new PasswordResetConfiguration().passwordResetLockoutCleanup(restrictedLockout);
            var service = new PasswordResetService(resets, hashes, ignored -> { }, restrictedCleanup);

            assertThat(service.confirm(0, reset.credential(), "NewPassword42!", "NewPassword42!"))
                    .isEqualTo(PasswordResetService.Result.PASSWORD_CHANGED_UNLOCK_UNCONFIRMED);
            assertThat(hashes.matches("NewPassword42!", storedHash(local))).isTrue();
            assertThat(hashes.matches("Original42!", storedHash(local))).isFalse();
            assertThat(lockout.isLocked(local.id())).isTrue();
            assertThat(resets.isUsable(0, reset.credential())).isFalse();
        } finally {
            connection.destroy();
        }
    }

    @Test
    void publicRequestRespondsUniformlyAndItsDeliveredLinkWorksWhileSignInIsLocked() throws Exception {
        var local = provider(0, true, hashes.hash("Original42!"), null);
        var pending = provider(1, false, hashes.hash("Original42!"), null);
        var google = provider(1, true, null, "google-reset-request-fixture");
        lockProvider(local.id());

        for (String email : List.of("unknown@example.test", pending.email(), google.email(), local.email())) {
            mvc.perform(post("/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\"}"))
                    .andExpect(status().isAccepted())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(content().string(""));
        }
        var mailpit = RestClient.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025));
        await().atMost(Duration.ofSeconds(10)).until(() -> mailbox(mailpit).size() == 1);
        var item = mailbox(mailpit).get(0);
        assertThat(item.path("To").path(0).path("Address").asText()).isEqualTo(local.email());
        var message = mailpit.get().uri("/api/v1/message/{id}", item.path("ID").asText()).retrieve().body(JsonNode.class);
        String link = message.path("Text").asText().lines()
                .filter(line -> line.startsWith("http://localhost:5173/auth/reset-password#"))
                .findFirst().orElseThrow(() -> new AssertionError("Reset email did not contain a fragment link"));
        var fragment = UriComponentsBuilder.newInstance().query(URI.create(link).getRawFragment()).build().getQueryParams();
        assertThat(lockout.isLocked(local.id())).isTrue();
        confirmThroughHttp(Integer.parseInt(fragment.getFirst("shard")), fragment.getFirst("token"))
                .andExpect(status().isOk());
        assertThat(hashes.matches("Original42!", storedHash(local))).isFalse();
        assertThat(hashes.matches("NewPassword42!", storedHash(local))).isTrue();
        assertThat(lockout.isLocked(local.id())).isFalse();
    }

    @Test
    void publicRequestRejectsAnOversizedBody() throws Exception {
        mvc.perform(post("/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{}" + " ".repeat(16 * 1024)))
                .andExpect(status().isPayloadTooLarge());
    }

    @Test
    void publicConfirmationRejectsInvalidOrReplayedLinksAndNeverIssuesASession() throws Exception {
        var local = provider(0, true, hashes.hash("Original42!"), null);
        lockProvider(local.id());
        var reset = resets.issue(local.email()).orElseThrow();

        confirmThroughHttp(1, reset.credential()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        assertThat(hashes.matches("Original42!", storedHash(local))).isTrue();
        assertThat(lockout.isLocked(local.id())).isTrue();

        confirmThroughHttp(0, reset.credential()).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("{\"status\":\"PASSWORD_CHANGED\"}", JsonCompareMode.STRICT));
        assertThat(hashes.matches("NewPassword42!", storedHash(local))).isTrue();
        assertThat(lockout.isLocked(local.id())).isFalse();
        confirmThroughHttp(0, reset.credential()).andExpect(status().isBadRequest());
    }

    @Test
    void publicConfirmationReportsCommittedPasswordWithUnconfirmedUnlock() throws Exception {
        var local = provider(0, true, hashes.hash("Original42!"), null);
        lockProvider(local.id());
        var reset = resets.issue(local.email()).orElseThrow();
        doThrow(new DataAccessResourceFailureException("fixture Redis unavailable"))
                .when(lockout).clearAfterPasswordReset(local.id());

        confirmThroughHttp(0, reset.credential()).andExpect(status().isOk())
                .andExpect(content().json("{\"status\":\"PASSWORD_CHANGED_UNLOCK_UNCONFIRMED\"}", JsonCompareMode.STRICT));
        assertThat(hashes.matches("NewPassword42!", storedHash(local))).isTrue();
        assertThat(lockout.isLocked(local.id())).isTrue();
        confirmThroughHttp(0, reset.credential()).andExpect(status().isBadRequest());
    }

    @Test
    void publicConfirmationUsesTheRequestFieldNameForPasswordMismatch() throws Exception {
        var local = provider(0, true, hashes.hash("Original42!"), null);
        var reset = resets.issue(local.email()).orElseThrow();

        confirmThroughHttp(0, reset.credential(), "OtherPass42!").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("repeatPassword"));
        assertThat(hashes.matches("Original42!", storedHash(local))).isTrue();
        assertThat(resets.isUsable(0, reset.credential())).isTrue();
    }

    @Test
    void concurrentHttpConfirmationsChangeThePasswordAndClearTheLockOnlyOnce() throws Exception {
        var local = provider(0, true, hashes.hash("Original42!"), null);
        lockProvider(local.id());
        var reset = resets.issue(local.email()).orElseThrow();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Integer> confirm = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent HTTP fixture did not start");
                }
                return confirmThroughHttp(0, reset.credential()).andReturn().getResponse().getStatus();
            };
            var first = pool.submit(confirm);
            var second = pool.submit(confirm);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 400);
        }
        verify(lockout).clearAfterPasswordReset(local.id());
        assertThat(hashes.matches("NewPassword42!", storedHash(local))).isTrue();
        assertThat(lockout.isLocked(local.id())).isFalse();
    }

    private static JsonNode mailbox(RestClient mailpit) {
        return mailpit.get().uri("/api/v1/messages").retrieve().body(JsonNode.class).path("messages");
    }

    private ResultActions confirmThroughHttp(int shardNo, String token) throws Exception {
        return confirmThroughHttp(shardNo, token, "NewPassword42!");
    }

    private ResultActions confirmThroughHttp(int shardNo, String token, String repeatPassword) throws Exception {
        return mvc.perform(post("/auth/password-reset/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shardNo":%d,"token":"%s","password":"NewPassword42!","repeatPassword":"%s"}
                                """.formatted(shardNo, token, repeatPassword)))
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(header().doesNotExist("Authorization"));
    }

    private void lockProvider(UUID providerId) {
        for (int i = 0; i < 4; i++) {
            assertThat(lockout.recordFailure(providerId)).isFalse();
        }
        assertThat(lockout.recordFailure(providerId)).isTrue();
    }

    private Optional<UUID> consumeAfter(CountDownLatch ready, PasswordResetRepository.Delivery reset, String hash)
            throws InterruptedException {
        if (!ready.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent reset fixture did not start");
        }
        return resets.consume(reset.shardNo(), reset.credential(), hash);
    }

    private Provider provider(int shardNo, boolean activated, String hash, String googleSubject) {
        UUID id = UUID.randomUUID();
        String email = id + "@example.test";
        String schema = AccountShard.schemaName(shardNo);
        jdbc.update("""
                INSERT INTO %s.provider_account (provider_id, email, phone, country_of_residence, company_name,
                    address, password_hash, google_subject, activated)
                VALUES (?, ?, ?, 'VN', 'Fixture', 'Fixture address', ?, ?, ?)
                """.formatted(schema), id, email, "+84" + id.toString().substring(0, 8), hash, googleSubject, activated);
        jdbc.update("INSERT INTO global.shard_directory (lookup_key, provider_id, shard_no) VALUES (?, ?, ?)",
                "email:" + email, id, shardNo);
        return new Provider(id, email, schema);
    }

    private String storedHash(Provider provider) {
        return jdbc.queryForObject("SELECT password_hash FROM " + provider.schema() + ".provider_account WHERE provider_id = ?",
                String.class, provider.id());
    }

    private record Provider(UUID id, String email, String schema) { }
}
