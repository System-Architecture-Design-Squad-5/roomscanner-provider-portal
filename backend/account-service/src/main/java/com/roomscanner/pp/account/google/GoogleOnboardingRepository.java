package com.roomscanner.pp.account.google;

import com.roomscanner.pp.account.google.GoogleOnboarding.Account;
import com.roomscanner.pp.account.identity.AccountShard;
import com.roomscanner.pp.account.registration.RegistrationValidator.Profile;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class GoogleOnboardingRepository {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    GoogleOnboardingRepository(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    Optional<Account> find(String subject) {
        var accounts = jdbc.query("""
                SELECT provider_id, shard_no FROM global.provider_google_identity WHERE google_subject = ?
                """, (row, n) -> new Account(row.getObject("provider_id", UUID.class), row.getInt("shard_no"), subject),
                subject);
        return accounts.stream().findFirst().map(account -> {
            String schema = AccountShard.schemaName(account.shardNo());
            boolean eligible = Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM %s.provider_account WHERE provider_id = ? AND google_subject = ?
                        AND activated AND password_hash IS NULL)
                    """.formatted(schema), Boolean.class, account.providerId(), subject));
            if (!eligible) {
                throw new ApiException(CommonErrorCode.SERVICE_UNAVAILABLE, "Could not locate the Google provider account.");
            }
            return account;
        });
    }

    @Transactional
    public void issue(String digest, String subject, String email, Instant expiresAt) {
        // Bound incidental cleanup and avoid waiting for tickets currently being redeemed.
        jdbc.update("""
                DELETE FROM global.provider_google_onboarding WHERE ticket_digest IN
                    (SELECT ticket_digest FROM global.provider_google_onboarding WHERE expires_at <= ?
                     ORDER BY expires_at LIMIT 100 FOR UPDATE SKIP LOCKED)
                """, clock.instant().atOffset(ZoneOffset.UTC));
        jdbc.update("""
                INSERT INTO global.provider_google_onboarding (ticket_digest, google_subject, verified_email, expires_at)
                VALUES (?, ?, ?, ?)
                """, digest, subject, email, expiresAt.atOffset(ZoneOffset.UTC));
    }

    @Transactional
    public Optional<Account> complete(String digest, Profile profile) {
        var tickets = jdbc.query("""
                SELECT google_subject, verified_email FROM global.provider_google_onboarding
                WHERE ticket_digest = ? FOR UPDATE
                """, (row, n) -> new Ticket(row.getString("google_subject"), row.getString("verified_email")), digest);
        if (tickets.isEmpty() || jdbc.update("""
                DELETE FROM global.provider_google_onboarding WHERE ticket_digest = ? AND expires_at > ?
                """, digest, clock.instant().atOffset(ZoneOffset.UTC)) == 0) {
            return Optional.empty();
        }
        Ticket ticket = tickets.getFirst();
        UUID providerId = UUID.randomUUID();
        int shardNo = AccountShard.forNormalizedEmail(ticket.email());
        int claimed = jdbc.update("""
                INSERT INTO global.provider_google_identity (google_subject, provider_id, shard_no)
                VALUES (?, ?, ?) ON CONFLICT (google_subject) DO NOTHING
                """, ticket.subject(), providerId, shardNo);
        if (claimed == 0) {
            // A concurrent ticket for the same verified subject completed first. Return that account, not a duplicate.
            return find(ticket.subject());
        }
        jdbc.update("""
                INSERT INTO global.shard_directory (lookup_key, provider_id, shard_no) VALUES (?, ?, ?), (?, ?, ?)
                """, "email:" + ticket.email(), providerId, shardNo, "phone:" + profile.phone(), providerId, shardNo);
        jdbc.update("""
                INSERT INTO %s.provider_account (provider_id, email, phone, country_of_residence, company_name, address,
                    google_subject, activated) VALUES (?, ?, ?, ?, ?, ?, ?, TRUE)
                """.formatted(AccountShard.schemaName(shardNo)), providerId, ticket.email(), profile.phone(),
                profile.countryOfResidence(), profile.companyName(), profile.address(), ticket.subject());
        return Optional.of(new Account(providerId, shardNo, ticket.subject()));
    }

    private record Ticket(String subject, String email) { }
}
