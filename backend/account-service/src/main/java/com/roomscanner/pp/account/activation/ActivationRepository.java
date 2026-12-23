package com.roomscanner.pp.account.activation;

import com.roomscanner.pp.account.activation.ActivationTokens.Issued;
import com.roomscanner.pp.account.identity.AccountShard;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class ActivationRepository {

    private static final Duration RESEND_COOLDOWN = Duration.ofMinutes(1);

    private final JdbcTemplate jdbc;
    private final Clock clock;

    ActivationRepository(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * Consumes the token and activates the linked account atomically. Confirmation and resend
     * serialize on the account row, including requests for different tokens on the same account.
     *
     * @param shardNo shard to search for the token
     * @param digest stored token lookup key, not the raw token
     * @return whether this transaction activated the account
     */
    @Transactional
    public boolean confirm(int shardNo, String digest) {
        String schema = AccountShard.schemaName(shardNo);
        var accounts = jdbc.queryForList("""
                SELECT a.provider_id FROM %1$s.provider_account a
                JOIN %1$s.provider_activation_token t ON a.provider_id = t.provider_id
                WHERE t.token_hash = ? AND NOT a.activated FOR UPDATE OF a
                """.formatted(schema), UUID.class, digest);
        if (accounts.isEmpty()) {
            return false;
        }

        UUID providerId = accounts.getFirst();
        // Check expiry after taking the account lock, not before a potentially blocking read.
        var now = clock.instant().atOffset(ZoneOffset.UTC);
        int consumed = jdbc.update("""
                UPDATE %s.provider_activation_token SET used_at = ?
                WHERE token_hash = ? AND provider_id = ? AND used_at IS NULL AND expires_at > ?
                """.formatted(schema), now, digest, providerId, now);
        if (consumed == 0) {
            return false;
        }
        jdbc.update("UPDATE " + schema + ".provider_account SET activated = TRUE WHERE provider_id = ?", providerId);
        return true;
    }

    /**
     * Issues at most one link per account per cooldown, counted from issuance rather than SMTP delivery.
     *
     * @param normalizedEmail lookup key value for the local account
     * @return delivery details, or empty if the account is ineligible or on cooldown
     */
    @Transactional
    public Optional<Delivery> issueForResend(String normalizedEmail) {
        var directory = jdbc.query("""
                SELECT provider_id, shard_no FROM global.shard_directory WHERE lookup_key = ?
                """, (rs, i) -> new Location(rs.getObject("provider_id", UUID.class), rs.getInt("shard_no")),
                "email:" + normalizedEmail);
        if (directory.isEmpty()) {
            return Optional.empty();
        }
        var location = directory.getFirst();
        String schema = AccountShard.schemaName(location.shardNo());
        var addresses = jdbc.queryForList("""
                SELECT email FROM %s.provider_account
                WHERE provider_id = ? AND email = ? AND NOT activated AND password_hash IS NOT NULL FOR UPDATE
                """.formatted(schema), String.class, location.providerId(), normalizedEmail);
        if (addresses.isEmpty()) {
            return Optional.empty();
        }

        var now = clock.instant().atOffset(ZoneOffset.UTC);
        // All current tokens use one fixed lifetime, so expiry minus that lifetime is issuance time.
        boolean coolingDown = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM %s.provider_activation_token WHERE provider_id = ? AND expires_at > ?)
                """.formatted(schema), Boolean.class, location.providerId(),
                now.plus(ActivationTokens.LIFETIME).minus(RESEND_COOLDOWN)));
        if (coolingDown) {
            return Optional.empty();
        }

        // Resend is public. Keep unexpired links usable so somebody else cannot invalidate a recipient's email.
        jdbc.update("""
                DELETE FROM %s.provider_activation_token WHERE provider_id = ? AND expires_at <= ? AND used_at IS NULL
                """.formatted(schema), location.providerId(), now);
        Issued token = ActivationTokens.issue(now.toInstant());
        jdbc.update("""
                INSERT INTO %s.provider_activation_token (token_hash, provider_id, expires_at) VALUES (?, ?, ?)
                """.formatted(schema), token.digest(), location.providerId(), token.expiresAt().atOffset(ZoneOffset.UTC));
        return Optional.of(new Delivery(location.shardNo(), addresses.getFirst(), token));
    }

    private record Location(UUID providerId, int shardNo) { }

    record Delivery(int shardNo, String email, Issued token) { }
}
