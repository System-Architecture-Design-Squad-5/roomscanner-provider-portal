package com.roomscanner.pp.account.reset;

import com.roomscanner.pp.account.identity.AccountShard;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
class PasswordResetRepository {

    static final Duration LIFETIME = Duration.ofMinutes(30);
    static final Duration DELIVERY_COOLDOWN = Duration.ofMinutes(1);

    private final JdbcTemplate jdbc;
    private final Clock clock;

    PasswordResetRepository(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Returns delivery material only for an activated local account, at most once per cooldown. */
    @Transactional
    public Optional<Delivery> issue(String normalizedEmail) {
        var locations = jdbc.query("""
                SELECT provider_id, shard_no FROM global.shard_directory WHERE lookup_key = ?
                """, (row, n) -> new Location(row.getObject("provider_id", UUID.class), row.getInt("shard_no")),
                "email:" + normalizedEmail);
        if (locations.isEmpty()) {
            return Optional.empty();
        }
        Location location = locations.getFirst();
        String schema = AccountShard.schemaName(location.shardNo());
        var emails = jdbc.queryForList("""
                SELECT email FROM %s.provider_account
                WHERE provider_id = ? AND email = ? AND activated AND password_hash IS NOT NULL
                    AND google_subject IS NULL
                FOR UPDATE
                """.formatted(schema), String.class, location.providerId(), normalizedEmail);
        if (emails.isEmpty()) {
            return Optional.empty();
        }

        var now = clock.instant().atOffset(ZoneOffset.UTC);
        boolean cooldown = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM %s.provider_password_reset WHERE provider_id = ? AND issued_at > ?)
                """.formatted(schema), Boolean.class, location.providerId(), now.minus(DELIVERY_COOLDOWN)));
        if (cooldown) {
            return Optional.empty();
        }
        jdbc.update("DELETE FROM " + schema + ".provider_password_reset WHERE provider_id = ? AND expires_at <= ?",
                location.providerId(), now);
        var token = PasswordResetTokens.issue();
        var expiresAt = now.plus(LIFETIME);
        jdbc.update("""
                INSERT INTO %s.provider_password_reset (token_hash, provider_id, issued_at, expires_at)
                VALUES (?, ?, ?, ?)
                """.formatted(schema), token.digest(), location.providerId(), now, expiresAt);
        return Optional.of(new Delivery(location.shardNo(), emails.getFirst(), token.value(), expiresAt.toInstant()));
    }

    /** A cheap preflight before Argon2. Redemption still checks these conditions under lock. */
    boolean isUsable(int shardNo, String credential) {
        var digest = PasswordResetTokens.digest(credential);
        if (digest.isEmpty() || (shardNo != 0 && shardNo != 1)) {
            return false;
        }
        var now = clock.instant().atOffset(ZoneOffset.UTC);
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM %1$s.provider_password_reset r JOIN %1$s.provider_account a
                    ON a.provider_id = r.provider_id WHERE r.token_hash = ? AND r.used_at IS NULL
                    AND r.issued_at <= ? AND r.expires_at > ?
                    AND a.activated AND a.password_hash IS NOT NULL AND a.google_subject IS NULL)
                """.formatted(AccountShard.schemaName(shardNo)), Boolean.class, digest.get(), now, now));
    }

    /**
     * Atomically consumes the link and replaces the password in a dedicated transaction. A successful
     * return to the application service is the commit boundary before the separate Redis operation.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<UUID> consume(int shardNo, String credential, String passwordHash) {
        var digest = PasswordResetTokens.digest(credential);
        if (digest.isEmpty() || (shardNo != 0 && shardNo != 1)) {
            return Optional.empty();
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("An encoded password is required");
        }
        String schema = AccountShard.schemaName(shardNo);
        var accounts = jdbc.queryForList("""
                SELECT a.provider_id FROM %1$s.provider_account a JOIN %1$s.provider_password_reset r
                    ON a.provider_id = r.provider_id
                WHERE r.token_hash = ? AND a.activated AND a.password_hash IS NOT NULL AND a.google_subject IS NULL
                FOR UPDATE OF a
                """.formatted(schema), UUID.class, digest.get());
        if (accounts.isEmpty()) {
            return Optional.empty();
        }
        UUID providerId = accounts.getFirst();
        var now = clock.instant().atOffset(ZoneOffset.UTC);
        int consumed = jdbc.update("""
                UPDATE %s.provider_password_reset SET used_at = ?
                WHERE token_hash = ? AND provider_id = ? AND issued_at <= ? AND expires_at > ? AND used_at IS NULL
                """.formatted(schema), now, digest.get(), providerId, now, now);
        if (consumed == 0) {
            return Optional.empty();
        }
        jdbc.update("UPDATE " + schema + ".provider_account SET password_hash = ? WHERE provider_id = ?",
                passwordHash, providerId);
        // Public requests don't invalidate earlier links; a successful reset does.
        jdbc.update("""
                UPDATE %s.provider_password_reset SET used_at = GREATEST(issued_at, ?)
                WHERE provider_id = ? AND used_at IS NULL
                """.formatted(schema), now, providerId);
        return Optional.of(providerId);
    }

    private record Location(UUID providerId, int shardNo) { }

    record Delivery(int shardNo, String email, String credential, Instant expiresAt) {
        @Override
        public String toString() {
            return "PasswordResetDelivery[redacted]";
        }
    }
}
