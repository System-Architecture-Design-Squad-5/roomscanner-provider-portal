package com.roomscanner.pp.account.activation;

import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class ActivationService {

    private static final Pattern TOKEN_FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");
    private final ActivationRepository repository;

    ActivationService(ActivationRepository repository) {
        this.repository = repository;
    }

    /**
     * Redeems a link without accepting an account ID from the caller. The stored token determines
     * which account can be activated.
     *
     * @param shardNo untrusted shard hint from the link
     * @param token raw token copied from the link
     * @return true only if this request activates the linked account; false for invalid, expired or used links
     */
    public boolean confirm(Integer shardNo, String token) {
        return shardNo != null && (shardNo == 0 || shardNo == 1) && token != null
                && TOKEN_FORMAT.matcher(token).matches()
                && repository.confirm(shardNo, ActivationTokens.digest(token));
    }
}
