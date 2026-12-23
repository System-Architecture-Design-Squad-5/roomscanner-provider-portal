package com.roomscanner.pp.account.login;

import com.roomscanner.pp.account.identity.AccountShard;
import java.util.Objects;
import java.util.UUID;

/** A location from the directory or routing cache, not proof of authentication. */
record LoginLocation(UUID providerId, int shardNo) {
    LoginLocation {
        Objects.requireNonNull(providerId, "Provider ID is required");
        AccountShard.schemaName(shardNo);
    }
}
