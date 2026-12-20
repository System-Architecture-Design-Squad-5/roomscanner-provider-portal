package com.roomscanner.pp.account.login;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/** A shared account lock independent of the identifier or account-service instance used to sign in. */
@Component
public class AccountLockout {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    private static final int MAX_FAILURES = 5;
    private static final RedisScript<Long> FAILURE_SCRIPT = RedisScript.of(
            new ClassPathResource("scripts/record_account_login_failure.lua"), Long.class);

    private final StringRedisTemplate redis;

    public AccountLockout(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Reads the current lock. Unavailable Redis state is an error rather than an unlocked account. */
    public boolean isLocked(UUID providerId) {
        Boolean locked = redis.hasKey(lockKey(providerId));
        if (locked == null) {
            throw new DataAccessResourceFailureException("Auth Redis did not return a lock state");
        }
        return locked;
    }

    /**
     * Records one failed password check and atomically applies the rolling window and lock threshold.
     * Attempts while locked do not extend the original lock.
     *
     * @param providerId stable account ID, shared by email and phone login
     * @return whether the account is now locked
     */
    public boolean recordFailure(UUID providerId) {
        Long locked = redis.execute(FAILURE_SCRIPT, List.of(failuresKey(providerId), lockKey(providerId)),
                UUID.randomUUID().toString(), Long.toString(WINDOW.toMillis()), Integer.toString(MAX_FAILURES),
                Long.toString(LOCK_DURATION.toMillis()));
        if (locked == null) {
            throw new DataAccessResourceFailureException("Auth Redis did not record the login failure");
        }
        return locked == 1L;
    }

    /** Clears the lock and its failure window after a successful, committed password reset. */
    public void clearAfterPasswordReset(UUID providerId) {
        redis.delete(List.of(failuresKey(providerId), lockKey(providerId)));
    }

    private static String failuresKey(UUID providerId) {
        return keyPrefix(providerId) + "failures";
    }

    private static String lockKey(UUID providerId) {
        return keyPrefix(providerId) + "locked";
    }

    private static String keyPrefix(UUID providerId) {
        return "lockout:{" + Objects.requireNonNull(providerId, "Provider ID is required") + "}:";
    }
}
