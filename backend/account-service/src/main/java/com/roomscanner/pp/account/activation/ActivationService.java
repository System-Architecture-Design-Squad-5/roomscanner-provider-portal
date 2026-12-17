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

    /** Returns false for invalid, expired, or already redeemed links without distinguishing them. */
    public boolean confirm(Integer shardNo, String token) {
        return shardNo != null && (shardNo == 0 || shardNo == 1) && token != null
                && TOKEN_FORMAT.matcher(token).matches()
                && repository.confirm(shardNo, ActivationTokens.digest(token));
    }
}
