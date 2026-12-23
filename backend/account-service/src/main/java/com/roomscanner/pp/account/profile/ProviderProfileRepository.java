package com.roomscanner.pp.account.profile;

import com.roomscanner.pp.account.identity.AccountShard;
import com.roomscanner.pp.account.profile.ProviderProfile.AuthProvider;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ProviderProfileRepository {

    private final JdbcTemplate jdbc;

    ProviderProfileRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** The email and phone entries of one account name the same shard. */
    Optional<Integer> findShard(UUID providerId) {
        return jdbc.queryForList("SELECT shard_no FROM global.shard_directory WHERE provider_id = ? LIMIT 1",
                Integer.class, providerId).stream().findFirst();
    }

    Optional<ProviderProfile> find(UUID providerId, int shardNo) {
        return jdbc.query("""
                SELECT provider_id, email, phone, country_of_residence, company_name, address, logo_url,
                       google_subject IS NOT NULL AS google
                FROM %s.provider_account WHERE provider_id = ? AND activated
                """.formatted(AccountShard.schemaName(shardNo)), (row, n) -> new ProviderProfile(
                        row.getObject("provider_id", UUID.class), row.getString("email"), row.getString("phone"),
                        row.getString("country_of_residence"), row.getString("company_name"),
                        row.getString("address"), row.getString("company_name"), row.getString("logo_url"),
                        row.getBoolean("google") ? AuthProvider.GOOGLE : AuthProvider.LOCAL), providerId)
                .stream().findFirst();
    }
}
