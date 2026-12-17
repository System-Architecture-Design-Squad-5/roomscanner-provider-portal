package com.roomscanner.pp.account.registration;

import com.roomscanner.pp.account.identity.AccountShard;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class RegistrationRepository {

    private final JdbcTemplate jdbc;

    RegistrationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Keeps the global identifier reservations and shard-local writes on one transaction-bound connection.
     *
     * @param account normalized account data and its encoded password
     * @param tokenDigest lookup key for the activation token, never the raw token
     * @param expiresAt deadline for redeeming the token
     * @throws ApiException if a login identifier has already been reserved
     */
    @Transactional
    public void insertPendingAccount(PendingAccount account, String tokenDigest, Instant expiresAt) {
        String schema = AccountShard.schemaName(account.shardNo());
        reserveIdentifier("email", account.email(), account);
        reserveIdentifier("phone", account.phone(), account);
        jdbc.update("""
                INSERT INTO %s.provider_account
                    (provider_id, email, phone, country_of_residence, company_name, address, password_hash)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """.formatted(schema), account.providerId(), account.email(), account.phone(),
                account.countryOfResidence(), account.companyName(), account.address(), account.passwordHash());
        jdbc.update("""
                INSERT INTO %s.provider_activation_token (token_hash, provider_id, expires_at)
                VALUES (?, ?, ?)
                """.formatted(schema), tokenDigest, account.providerId(), expiresAt.atOffset(ZoneOffset.UTC));
    }

    private void reserveIdentifier(String type, String value, PendingAccount account) {
        // Let the unique index resolve concurrent claims without a separate availability check.
        String key = type + ":" + value;
        int inserted = jdbc.update("""
                INSERT INTO global.shard_directory (lookup_key, provider_id, shard_no)
                VALUES (?, ?, ?)
                ON CONFLICT (lookup_key) DO NOTHING
                """, key, account.providerId(), account.shardNo());
        if (inserted == 0) {
            throw new ApiException(CommonErrorCode.STATE_CONFLICT, "A provider account already uses this " + type + ".",
                    List.of(new ErrorDetail(type, "Already registered.")));
        }
    }

    /** Data prepared for the shard write, without the plaintext password or raw activation token. */
    record PendingAccount(UUID providerId, int shardNo, String email, String phone, String countryOfResidence,
                          String companyName, String address, String passwordHash) {
        @Override
        public String toString() {
            return "PendingAccount[providerId=" + providerId + ", shardNo=" + shardNo + "]";
        }
    }
}
