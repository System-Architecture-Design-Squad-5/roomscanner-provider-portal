package com.roomscanner.pp.account.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.roomscanner.pp.account.activation.ActivationDeliveryService;
import com.roomscanner.pp.account.activation.ActivationService;
import com.roomscanner.pp.account.activation.ActivationTokens;
import com.roomscanner.pp.account.identity.AccountShard;
import com.roomscanner.pp.account.identity.PasswordHashes;
import com.roomscanner.pp.account.registration.RegistrationRepository.PendingAccount;
import com.roomscanner.pp.account.registration.RegistrationService.PendingRegistration;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class RegistrationServiceIT {

    private static final String PASSWORD = "Provider42!";
    private static final Instant NOW = Instant.parse("2026-10-01T12:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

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
    PasswordHashes passwordHashes;

    @Autowired
    ActivationService activation;

    @Autowired
    ActivationDeliveryService delivery;

    @MockitoBean
    JavaMailSender mailSender;

    @Autowired
    @Qualifier("activationMailExecutor")
    ThreadPoolTaskExecutor mailExecutor;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @BeforeEach
    void clearRegistrations() {
        jdbc.execute("""
                TRUNCATE global.shard_directory,
                         shard_0.provider_password_reset, shard_0.provider_activation_token, shard_0.provider_account,
                         shard_1.provider_password_reset, shard_1.provider_activation_token, shard_1.provider_account
                """);
    }

    @Test
    void passwordResetEndpointsAreDisabledByDefault() throws Exception {
        for (String path : List.of("/auth/password-reset/request", "/auth/password-reset/confirm")) {
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isNotFound());
        }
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
        assertThat(passwordHashes.matches(PASSWORD, passwordHash)).isTrue();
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
                "+6512345679", "VN", "Room Co", "12 Main St", passwordHashes.hash(PASSWORD));

        assertThatThrownBy(() -> repository.insertPendingAccount(failed,
                ActivationTokens.digest(original.activationToken()), original.expiresAt()))
                .isInstanceOf(DuplicateKeyException.class);

        assertThat(providerRows(AccountShard.schemaName(original.shardNo()), failed.providerId())).isZero();
        assertThat(jdbc.queryForList("SELECT lookup_key FROM global.shard_directory", String.class))
                .containsExactlyInAnyOrder("email:hotel@example.com", "phone:+6512345678");
        assertRegistrationCounts(1);
    }

    @Test
    void confirmsOnlyTheLinkedAccountAndRejectsReplay() {
        var pending = service.register(registration("hotel@example.com", "+6512345678"));
        var other = service.register(registration("second@example.com", "+6512345679"));

        assertThat(activation.confirm(1 - pending.shardNo(), pending.activationToken())).isFalse();
        assertThat(activation.confirm(31, pending.activationToken())).isFalse();
        assertThat(activation.confirm(pending.shardNo(), "invalid")).isFalse();
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isTrue();
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isFalse();
        assertThat(isActivated(pending)).isTrue();
        assertThat(isActivated(other)).isFalse();
        assertThat(tokenUsedAt(pending)).isEqualTo(NOW.atOffset(ZoneOffset.UTC));
    }

    @Test
    void expiresAtTheDeadlineWithoutConsumingTheToken() {
        var pending = service.register(registration("hotel@example.com", "+6512345678"));
        jdbc.update("UPDATE " + AccountShard.schemaName(pending.shardNo())
                + ".provider_activation_token SET expires_at = ? WHERE provider_id = ?",
                NOW.atOffset(ZoneOffset.UTC), pending.providerId());

        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isFalse();
        assertThat(isActivated(pending)).isFalse();
        assertThat(tokenUsedAt(pending)).isNull();
    }

    @Test
    void concurrentConfirmationHasExactlyOneWinner() throws Exception {
        var pending = service.register(registration("alpha@example.com", "+6512345678"));
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> confirm = () -> {
                start.await(5, TimeUnit.SECONDS);
                return activation.confirm(pending.shardNo(), pending.activationToken());
            };
            var first = pool.submit(confirm);
            var second = pool.submit(confirm);
            assertThat(new boolean[] {first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(isActivated(pending)).isTrue();
        assertThat(tokenUsedAt(pending)).isEqualTo(NOW.atOffset(ZoneOffset.UTC));
    }

    @Test
    void rollsBackTokenConsumptionIfTheAccountUpdateFails() {
        var pending = service.register(registration("hotel@example.com", "+6512345678"));
        String table = AccountShard.schemaName(pending.shardNo()) + ".provider_account";
        jdbc.execute("ALTER TABLE " + table + " ADD CONSTRAINT test_no_activation CHECK (NOT activated)");
        try {
            assertThatThrownBy(() -> activation.confirm(pending.shardNo(), pending.activationToken()))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThat(isActivated(pending)).isFalse();
            assertThat(tokenUsedAt(pending)).isNull();
        } finally {
            jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT test_no_activation");
        }
    }

    @Test
    void resendsAfterDeliveryFailureAndCooldown() {
        var pending = service.register(registration("hotel@example.com", "+6512345678"));
        doThrow(new MailSendException("SMTP unavailable")).doNothing()
                .when(mailSender).send(any(SimpleMailMessage.class));

        delivery.deliver(pending);
        assertThat(isActivated(pending)).isFalse();
        delivery.resend(pending.email());
        verify(mailSender, timeout(5_000)).send(any(SimpleMailMessage.class));

        ageTokenPastResendCooldown(pending);
        delivery.resend(" HOTEL@EXAMPLE.COM ");
        var messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5_000).times(2)).send(messages.capture());
        var resent = messages.getValue();
        assertThat(resent.getTo()).containsExactly(pending.email());
        String fragment = resent.getText().lines().filter(line -> line.contains("#shard=")).findFirst().orElseThrow();
        String newToken = fragment.substring(fragment.indexOf("&token=") + "&token=".length());
        assertThat(fragment).startsWith("http://localhost:5173/auth/activate#shard=" + pending.shardNo());
        assertThat(newToken).isNotEqualTo(pending.activationToken());
        assertThat(activation.confirm(pending.shardNo(), newToken)).isTrue();
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isFalse();
        delivery.resend(pending.email());
        assertThat(tokenCount(pending)).isEqualTo(2);
    }

    @Test
    void concurrentResendsIssueOneLinkAndDoNotInvalidateTheOriginal() throws Exception {
        var pending = service.register(registration("alpha@example.com", "+6512345678"));
        delivery.resend("nobody@example.com");
        verifyNoInteractions(mailSender);
        ageTokenPastResendCooldown(pending);
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Void> resend = () -> {
                start.await(5, TimeUnit.SECONDS);
                delivery.resend(pending.email());
                return null;
            };
            var first = pool.submit(resend);
            var second = pool.submit(resend);
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        }
        assertThat(tokenCount(pending)).isEqualTo(2);
        verify(mailSender, timeout(5_000)).send(any(SimpleMailMessage.class));
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isTrue();
    }

    @Test
    void registrationAndActivationHttpResponsesNeverReturnAToken() throws Exception {
        String body = json.writeValueAsString(registration("hotel@example.com", "+6512345678"));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted()).andExpect(content().string(""));
        var messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5_000)).send(messages.capture());
        String link = messages.getValue().getText().lines().filter(line -> line.contains("#shard=")).findFirst().orElseThrow();
        String token = link.split("&token=", 2)[1];
        String confirm = json.writeValueAsString(Map.of("shardNo", 0, "token", token));
        mvc.perform(get("/auth/activate/confirm")).andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/auth/activate/confirm").contentType(MediaType.APPLICATION_JSON).content(confirm))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        mvc.perform(post("/auth/activate/confirm").contentType(MediaType.APPLICATION_JSON).content(confirm))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.details[0].field").value("email"));
        for (String email : new String[] {"hotel@example.com", "nobody@example.com"}) {
            String resend = json.writeValueAsString(Map.of("email", email));
            mvc.perform(post("/auth/activate/resend").contentType(MediaType.APPLICATION_JSON).content(resend))
                    .andExpect(status().isAccepted()).andExpect(content().string(""));
        }
        assertRegistrationCounts(1);
    }

    @Test
    void returnsAcceptedWhileSmtpIsStillBlocked() throws Exception {
        var sending = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var sent = new CountDownLatch(1);
        doAnswer(call -> {
            sending.countDown();
            try {
                assertThat(release.await(20, TimeUnit.SECONDS)).isTrue();
                return null;
            } finally {
                sent.countDown();
            }
        }).when(mailSender).send(any(SimpleMailMessage.class));

        String body = json.writeValueAsString(registration("hotel@example.com", "+6512345678"));
        try (var requests = Executors.newSingleThreadExecutor()) {
            try {
                var response = requests.submit(() -> mvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn());
                assertThat(sending.await(10, TimeUnit.SECONDS)).isTrue();
                var result = response.get(5, TimeUnit.SECONDS);
                assertThat(result.getResponse().getStatus()).isEqualTo(202);
                assertThat(result.getResponse().getContentAsString()).isEmpty();
                assertRegistrationCounts(1);
            } finally {
                release.countDown();
            }
            assertThat(sent.await(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void saturatedMailExecutorLeavesRegistrationRecoverableByResend() throws Exception {
        int workers = mailExecutor.getMaxPoolSize();
        int capacity = mailExecutor.getQueueCapacity();
        var occupied = new CountDownLatch(workers);
        var release = new CountDownLatch(1);
        var drained = new CountDownLatch(capacity);
        String email = "hotel@example.com";
        try {
            for (int i = 0; i < workers; i++) {
                mailExecutor.execute(() -> {
                    occupied.countDown();
                    try {
                        release.await(20, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
            assertThat(occupied.await(5, TimeUnit.SECONDS)).isTrue();
            for (int i = 0; i < capacity; i++) {
                mailExecutor.execute(drained::countDown);
            }

            String body = json.writeValueAsString(registration(email, "+6512345678"));
            mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isAccepted()).andExpect(content().string(""));
            verifyNoInteractions(mailSender);
            assertRegistrationCounts(1);
        } finally {
            release.countDown();
        }
        assertThat(drained.await(5, TimeUnit.SECONDS)).isTrue();

        UUID providerId = jdbc.queryForObject("SELECT provider_id FROM global.shard_directory WHERE lookup_key = ?",
                UUID.class, "email:" + email);
        ageTokenPastResendCooldown(AccountShard.forNormalizedEmail(email), providerId);
        mvc.perform(post("/auth/activate/resend").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isAccepted()).andExpect(content().string(""));
        var message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5_000)).send(message.capture());
        assertThat(message.getValue().getTo()).containsExactly(email);
    }

    @ParameterizedTest
    @CsvSource({
        "a.b@example.com,+6512345678,Provider42!,email",
        "a@nodot,+6512345678,Provider42!,email",
        "a@@example.com,+6512345678,Provider42!,email",
        "a@example.com,+999123,Provider42!,phone",
        "a@example.com,+651234567890123,Provider42!,phone",
        "a@example.com,+6512345678,Short1!,password",
        "a@example.com,+6512345678,provider42!,password",
        "a@example.com,+6512345678,ProviderABC!,password",
        "a@example.com,+6512345678,Provider42,password"
    })
    void rejectsInvalidSrsInputAtTheHttpBoundary(String email, String phone, String password, String field) throws Exception {
        String body = json.writeValueAsString(new LocalRegistration(email, phone, "VN", "Room Co", "12 Main St",
                password, password));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value(field));
        assertRegistrationCounts(0);
        verifyNoInteractions(mailSender);
    }

    @Test
    void checksRequiredFieldsAndSrsLengthBoundariesThroughTheApi() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details[*].field").value(
                        containsInAnyOrder("email", "phone", "countryOfResidence", "companyName",
                                "address", "password", "repeatPassword")));
        String maxEmail = "a@" + ("a".repeat(63) + ".").repeat(3) + "b".repeat(60);
        assertThat(maxEmail).hasSize(254);
        String atLimits = json.writeValueAsString(new LocalRegistration(maxEmail, "+65123456789012", "VN", "Room Co",
                "12 Main St", "Abcdef1!", "Abcdef1!"));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(atLimits.replace(maxEmail, maxEmail + "b")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details[0].field").value("email"));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(atLimits))
                .andExpect(status().isAccepted());
        assertRegistrationCounts(1);
        verify(mailSender, timeout(5_000)).send(any(SimpleMailMessage.class));
    }

    @ParameterizedTest
    @CsvSource({"email, 123", "phone, true", "countryOfResidence, {}", "companyName, 123", "address, true",
        "password, []", "repeatPassword, 123"})
    void rejectsNonStringJsonValuesBeforeValidationOrPersistence(String field, String value) throws Exception {
        ObjectNode body = json.valueToTree(registration("hotel@example.com", "+6512345678"));
        body.set(field, json.readTree(value));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.message").value("Malformed request."));
        assertRegistrationCounts(0);
        verifyNoInteractions(mailSender);
    }

    @ParameterizedTest
    @ValueSource(strings = {"companyName", "address"})
    void rejectsNulInProfileTextBeforePersistence(String field) throws Exception {
        ObjectNode body = json.valueToTree(registration("hotel@example.com", "+6512345678"));
        body.put(field, "Room" + '\0' + "Co");
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value(field));
        assertRegistrationCounts(0);
        verifyNoInteractions(mailSender);
    }

    @Test
    void boundsRequestBodiesAndPasswordsBeforeAnyWrite() throws Exception {
        String longPassword = PASSWORD + "x".repeat(256);
        String body = json.writeValueAsString(new LocalRegistration("a@example.com", "+6512345678", "VN", "Room Co",
                "12 Main St", longPassword, longPassword));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details[0].field").value("password"));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}" + " ".repeat(16 * 1024)))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.error.code").value("PAYLOAD_TOO_LARGE"));
        mvc.perform(post("/auth/register").contentType(MediaType.TEXT_PLAIN).content("{}"))
                .andExpect(status().isUnsupportedMediaType());
        assertRegistrationCounts(0);
        verifyNoInteractions(mailSender);
    }

    private void ageTokenPastResendCooldown(PendingRegistration pending) {
        ageTokenPastResendCooldown(pending.shardNo(), pending.providerId());
    }

    private void ageTokenPastResendCooldown(int shardNo, UUID providerId) {
        jdbc.update("UPDATE " + AccountShard.schemaName(shardNo)
                + ".provider_activation_token SET expires_at = expires_at - interval '1 minute' WHERE provider_id = ?",
                providerId);
    }

    private long tokenCount(PendingRegistration pending) {
        return jdbc.queryForObject("SELECT count(*) FROM " + AccountShard.schemaName(pending.shardNo())
                + ".provider_activation_token WHERE provider_id = ?", Long.class, pending.providerId());
    }

    private boolean isActivated(PendingRegistration pending) {
        return jdbc.queryForObject("SELECT activated FROM " + AccountShard.schemaName(pending.shardNo())
                + ".provider_account WHERE provider_id = ?", Boolean.class, pending.providerId());
    }

    private OffsetDateTime tokenUsedAt(PendingRegistration pending) {
        return jdbc.queryForObject("SELECT used_at FROM " + AccountShard.schemaName(pending.shardNo())
                + ".provider_activation_token WHERE token_hash = ?",
                (rs, i) -> rs.getObject(1, OffsetDateTime.class), ActivationTokens.digest(pending.activationToken()));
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
