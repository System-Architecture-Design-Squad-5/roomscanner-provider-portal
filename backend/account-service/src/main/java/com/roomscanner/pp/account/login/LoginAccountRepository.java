package com.roomscanner.pp.account.login;

import com.roomscanner.pp.account.identity.AccountShard;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class LoginAccountRepository {

    private final JdbcTemplate jdbc;

    LoginAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Matches both the routed provider ID and the canonical identifier on exactly one shard. */
    Optional<Credentials> find(LoginRouting.Target target) {
        var identifier = target.identifier();
        String schema = AccountShard.schemaName(target.location().shardNo());
        String column = switch (identifier.kind()) {
            case EMAIL -> "email";
            case PHONE -> "phone";
        };
        return jdbc.query("""
                SELECT activated, password_hash FROM %s.provider_account WHERE provider_id = ? AND %s = ?
                """.formatted(schema, column), (rs, row) -> new Credentials(rs.getBoolean("activated"),
                        rs.getString("password_hash")), target.location().providerId(), identifier.value())
                .stream().findFirst();
    }

    record Credentials(boolean activated, String passwordHash) {
        @Override
        public String toString() {
            return "LoginCredentials[redacted]";
        }
    }
}
