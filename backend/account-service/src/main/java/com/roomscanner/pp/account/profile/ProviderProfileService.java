package com.roomscanner.pp.account.profile;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ProviderProfileService {

    private final ProviderProfileRepository repository;

    ProviderProfileService(ProviderProfileRepository repository) {
        this.repository = repository;
    }

    /** Asks the directory for the account's shard, then reads that shard only (PP-PROFILE-U01). */
    public ProviderProfile get(UUID providerId) {
        return repository.findShard(providerId)
                .flatMap(shardNo -> repository.find(providerId, shardNo))
                // A valid token for an account that no longer exists: sign in again.
                .orElseThrow(() -> new ApiException(CommonErrorCode.UNAUTHORIZED, "Sign in to continue."));
    }
}
