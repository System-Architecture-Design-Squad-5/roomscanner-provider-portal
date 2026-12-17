package com.roomscanner.pp.account.activation;

import com.roomscanner.pp.account.identity.AccountShard;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class ActivationRepository {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    ActivationRepository(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Consumes the token and activates only the account linked by its stored digest. */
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
}
