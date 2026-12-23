package com.roomscanner.pp.account.login;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class LoginDirectory {

    private final JdbcTemplate jdbc;

    LoginDirectory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Looks up the stored placement without querying any account shard or rehashing the email. */
    Optional<LoginLocation> find(LocalLoginIdentifier identifier) {
        return jdbc.query("""
                SELECT provider_id, shard_no FROM global.shard_directory WHERE lookup_key = ?
                """, (rs, row) -> new LoginLocation(rs.getObject("provider_id", UUID.class), rs.getInt("shard_no")),
                identifier.directoryKey()).stream().findFirst();
    }
}
