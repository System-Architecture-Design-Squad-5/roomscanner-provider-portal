package com.roomscanner.pp.account.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.roomscanner.pp.account.activation.ActivationTokens;
import com.roomscanner.pp.account.identity.AccountShard;
import com.roomscanner.pp.account.identity.PasswordHashes;
import com.roomscanner.pp.account.registration.RegistrationRepository.PendingAccount;
import com.roomscanner.pp.account.registration.RegistrationService.PendingRegistration;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class RegistrationServiceIT {

    private static final String PASSWORD = "Provider42!";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("ACCOUNT_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("ACCOUNT_DB_USER", POSTGRES::getUsername);
        registry.add("ACCOUNT_DB_PASSWORD", POSTGRES::getPassword);
    }

    @Autowired
    RegistrationService service;

    @Autowired
    RegistrationRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void clearRegistrations() {
        jdbc.execute("""
                TRUNCATE global.shard_directory,
                         shard_0.provider_activation_token, shard_0.provider_account,
                         shard_1.provider_activation_token, shard_1.provider_account
                """);
    }

    @ParameterizedTest
    @CsvSource({"' HOTEL@EXAMPLE.COM ', hotel@example.com, 0", "' ALPHA@EXAMPLE.COM ', alpha@example.com, 1"})
    void persistsAnInactiveAccountAndItsTokenOnTheSelectedShard(String email, String normalizedEmail, int shardNo) {
        PendingRegistration pending = service.register(registration(email, " +6512345678 "));
        String schema = AccountShard.schemaName(shardNo);

        assertThat(pending.shardNo()).isEqualTo(shardNo);
        assertThat(pending.email()).isEqualTo(normalizedEmail);
        Map<String, Object> account = jdbc.queryForMap("""
                SELECT email, phone, country_of_residence, company_name, address, password_hash, activated
                FROM %s.provider_account WHERE provider_id = ?
                """.formatted(schema), pending.providerId());
        assertThat(account).containsEntry("activated", false).containsEntry("email", normalizedEmail)
                .containsEntry("phone", "+6512345678").containsEntry("country_of_residence", "VN")
                .containsEntry("company_name", "Room Co").containsEntry("address", "12 Main St");
        String passwordHash = (String) account.get("password_hash");
        assertThat(passwordHash).isNotEqualTo(PASSWORD);
        assertThat(PasswordHashes.matches(PASSWORD, passwordHash)).isTrue();
        assertThat(providerRows(AccountShard.schemaName(1 - shardNo), pending.providerId())).isZero();

        jdbc.queryForObject("""
                SELECT token_hash, expires_at, used_at FROM %s.provider_activation_token WHERE provider_id = ?
                """.formatted(schema), (rs, rowNum) -> {
                    assertThat(rs.getString("token_hash")).isEqualTo(ActivationTokens.digest(pending.activationToken()));
                    assertThat(rs.getString("token_hash")).isNotEqualTo(pending.activationToken());
                    assertThat(rs.getObject("expires_at", OffsetDateTime.class).toInstant())
                            .isCloseTo(pending.expiresAt(), within(1, ChronoUnit.MICROS));
                    assertThat(rs.getObject("used_at")).isNull();
                    return true;
                }, pending.providerId());
        assertThat(jdbc.queryForList("""
                SELECT lookup_key FROM global.shard_directory WHERE provider_id = ? AND shard_no = ?
                """, String.class, pending.providerId(), shardNo))
                .containsExactlyInAnyOrder("email:" + normalizedEmail, "phone:+6512345678");
    }

    @Test
    void rejectsInvalidInputBeforeWriting() {
        assertThatThrownBy(() -> service.register(registration("hotel@example.com", "+999123")))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.errorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR));
        assertRegistrationCounts(0);
    }

    @Test
    void rejectsDuplicateNormalizedEmailWithoutReservingAnotherPhone() {
        service.register(registration("hotel@example.com", "+6512345678"));

        assertThatThrownBy(() -> service.register(registration(" HOTEL@EXAMPLE.COM ", "+6512345679")))
                .isInstanceOfSatisfying(ApiException.class, error -> assertConflict(error, "email"));
        assertRegistrationCounts(1);
        assertThat(jdbc.queryForList("SELECT lookup_key FROM global.shard_directory", String.class))
                .containsExactlyInAnyOrder("email:hotel@example.com", "phone:+6512345678");
    }

    @Test
    void concurrentRegistrationsOnDifferentShardsCannotShareOnePhone() throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> registerWithSharedPhone("hotel@example.com", start));
            var second = pool.submit(() -> registerWithSharedPhone("alpha@example.com", start));

            assertThat(new boolean[] {first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(true, false);
        }
        assertRegistrationCounts(1);
    }

    @Test
    void rollsBackTheAccountAndBothDirectoryEntriesIfTheTokenWriteFails() {
        PendingRegistration original = service.register(registration("hotel@example.com", "+6512345678"));
        PendingAccount failed = new PendingAccount(UUID.randomUUID(), original.shardNo(), "second@example.com",
                "+6512345679", "VN", "Room Co", "12 Main St", PasswordHashes.hash(PASSWORD));

        assertThatThrownBy(() -> repository.insertPendingAccount(failed,
                ActivationTokens.digest(original.activationToken()), original.expiresAt()))
                .isInstanceOf(DuplicateKeyException.class);

        assertThat(providerRows(AccountShard.schemaName(original.shardNo()), failed.providerId())).isZero();
        assertThat(jdbc.queryForList("SELECT lookup_key FROM global.shard_directory", String.class))
                .containsExactlyInAnyOrder("email:hotel@example.com", "phone:+6512345678");
        assertRegistrationCounts(1);
    }

    private boolean registerWithSharedPhone(String email, CyclicBarrier start) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        try {
            service.register(registration(email, "+6512345678"));
            return true;
        } catch (ApiException error) {
            assertConflict(error, "phone");
            return false;
        }
    }

    private static void assertConflict(ApiException error, String field) {
        assertThat(error.errorCode()).isEqualTo(CommonErrorCode.STATE_CONFLICT);
        assertThat(error.details()).extracting(ErrorDetail::field).containsExactly(field);
    }

    private void assertRegistrationCounts(int expected) {
        assertThat(jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM shard_0.provider_account) + (SELECT count(*) FROM shard_1.provider_account)
                """, Long.class)).isEqualTo(expected);
        assertThat(jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM shard_0.provider_activation_token)
                     + (SELECT count(*) FROM shard_1.provider_activation_token)
                """, Long.class)).isEqualTo(expected);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM global.shard_directory", Long.class)).isEqualTo(2L * expected);
    }

    private long providerRows(String schema, UUID providerId) {
        return jdbc.queryForObject("SELECT count(*) FROM " + schema + ".provider_account WHERE provider_id = ?",
                Long.class, providerId);
    }

    private static LocalRegistration registration(String email, String phone) {
        return new LocalRegistration(email, phone, "VN", "Room Co", "12 Main St", PASSWORD, PASSWORD);
    }
}
