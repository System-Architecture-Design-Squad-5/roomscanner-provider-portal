package com.roomscanner.pp.account.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.pp.account.google.GoogleIdentityVerifier.VerifiedIdentity;
import com.roomscanner.pp.account.identity.AccountShard;
import com.roomscanner.pp.common.error.ApiException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
class GoogleOnboardingIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("ACCOUNT_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("ACCOUNT_DB_USER", POSTGRES::getUsername);
        registry.add("ACCOUNT_DB_PASSWORD", POSTGRES::getPassword);
    }

    @Autowired GoogleOnboarding onboarding;
    @Autowired GoogleAuthorizationAttempts authorization;
    @Autowired JdbcTemplate jdbc;

    @Test
    void authorizationAttemptsAreBrowserBoundSingleUseAndExpiring() {
        var first = authorization.create();
        var other = authorization.create();
        assertThat(authorization.take(first.state(), other.browserBinding())).isEmpty();
        var consumed = authorization.take(first.state(), first.browserBinding()).orElseThrow();
        assertThat(consumed.nonce()).isEqualTo(first.nonce());
        assertThat(consumed.pkceVerifier()).hasSize(43).isNotEqualTo(first.codeChallenge());
        assertThat(authorization.take(first.state(), first.browserBinding())).isEmpty();
        jdbc.update("UPDATE global.provider_google_authorization_attempt SET expires_at = CURRENT_TIMESTAMP - INTERVAL '1 minute'");
        assertThat(authorization.take(other.state(), other.browserBinding())).isEmpty();
    }

    @Test
    void onlyRequestsMissingFieldsAndReturnsToTheSamePasswordlessAccount() {
        var identity = new VerifiedIdentity("returning", "Provider+Google@example.test");
        var pending = (GoogleOnboarding.Pending) onboarding.begin(identity);
        assertThat(pending.missingFields()).containsExactly("phone", "countryOfResidence", "companyName", "address");
        assertThat(pending.toString()).doesNotContain(pending.signUpToken());
        assertThat(jdbc.queryForObject("SELECT ticket_digest FROM global.provider_google_onboarding WHERE google_subject = ?",
                String.class, identity.subject())).isNotEqualTo(pending.signUpToken()).hasSize(64);
        var account = complete(pending, "+6501234580");
        assertThat(account.shardNo()).isEqualTo(AccountShard.forNormalizedEmail("provider+google@example.test"));
        var row = jdbc.queryForMap("SELECT email, activated, password_hash, country_of_residence FROM "
                + AccountShard.schemaName(account.shardNo()) + ".provider_account WHERE provider_id = ?", account.providerId());
        assertThat(row).containsEntry("email", "provider+google@example.test").containsEntry("activated", true)
                .containsEntry("password_hash", null).containsEntry("country_of_residence", "VN");
        assertThat(onboarding.begin(new VerifiedIdentity(identity.subject(), "changed@example.test"))).isEqualTo(account);
        assertThatThrownBy(() -> complete(pending, "+6501234580")).isInstanceOf(ApiException.class);
    }

    @Test
    void expiredOrInventedTicketsDoNotWriteAccounts() {
        var pending = (GoogleOnboarding.Pending) onboarding.begin(new VerifiedIdentity("expire", "expire@example.test"));
        jdbc.update("UPDATE global.provider_google_onboarding SET expires_at = CURRENT_TIMESTAMP - INTERVAL '1 minute' "
                + "WHERE google_subject = ?", "expire");
        assertThatThrownBy(() -> complete(pending, "+6501234581")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> onboarding.complete("invented", "+6501234581", "VN", "Company", "Street"))
                .isInstanceOf(ApiException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM global.provider_google_identity WHERE google_subject = ?",
                Integer.class, "expire")).isZero();
    }

    @Test
    void collisionWithAnExistingIdentifierDoesNotLinkOrConsumeTheTicket() {
        UUID local = UUID.randomUUID();
        jdbc.update("INSERT INTO global.shard_directory (lookup_key, provider_id, shard_no) VALUES (?, ?, 0)",
                "email:existing@example.test", local);
        var pending = (GoogleOnboarding.Pending) onboarding.begin(new VerifiedIdentity("collision", "existing@example.test"));
        assertThatThrownBy(() -> complete(pending, "+6501234582")).isInstanceOf(ApiException.class);
        assertThat(jdbc.queryForObject("SELECT provider_id FROM global.shard_directory WHERE lookup_key = ?",
                UUID.class, "email:existing@example.test")).isEqualTo(local);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM global.provider_google_identity WHERE google_subject = ?",
                Integer.class, "collision")).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM global.provider_google_onboarding WHERE google_subject = ?",
                Integer.class, "collision")).isOne();
    }

    @Test
    void competingTicketsForTheSameGoogleSubjectCreateOneAccount() throws Exception {
        var identity = new VerifiedIdentity("competing", "competing@example.test");
        var a = (GoogleOnboarding.Pending) onboarding.begin(identity);
        var b = (GoogleOnboarding.Pending) onboarding.begin(identity);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> { start.await(5, TimeUnit.SECONDS); return complete(a, "+6501234583"); });
            var second = pool.submit(() -> { start.await(5, TimeUnit.SECONDS); return complete(b, "+6501234584"); });
            start.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(second.get(10, TimeUnit.SECONDS));
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM global.provider_google_identity WHERE google_subject = ?",
                Integer.class, identity.subject())).isOne();
    }

    private GoogleOnboarding.Account complete(GoogleOnboarding.Pending pending, String phone) {
        return onboarding.complete(pending.signUpToken(), phone, "vn", "Company", "Street");
    }
}
