package com.roomscanner.pp.account.login;

import com.roomscanner.pp.account.identity.PasswordHashes;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/** Local sign-in for the session issuer. This service does not create or return a session. */
@Service
public class LocalAuthentication {

    private static final Logger log = LoggerFactory.getLogger(LocalAuthentication.class);

    private final LoginRouting routing;
    private final LoginAccountRepository accounts;
    private final PasswordHashes passwords;
    private final AccountLockout lockout;

    LocalAuthentication(LoginRouting routing, LoginAccountRepository accounts, PasswordHashes passwords,
            AccountLockout lockout) {
        this.routing = routing;
        this.accounts = accounts;
        this.passwords = passwords;
        this.lockout = lockout;
    }

    /**
     * Authenticates an activated local account using either canonical identifier. Only a {@link Principal}
     * authorizes session issuance; dependency outage or password capacity errors never do.
     * Rejection reasons are internal and must not be forwarded verbatim to unauthenticated clients.
     */
    public Result authenticate(String identifier, String password) {
        if (password == null || password.isEmpty() || password.length() > PasswordHashes.MAX_PASSWORD_LENGTH) {
            return Rejection.INVALID_CREDENTIALS;
        }
        try {
            return routing.resolve(identifier).<Result>map(target -> authenticate(target, password))
                    .orElse(Rejection.INVALID_CREDENTIALS);
        } catch (DataAccessException failed) {
            // Database exception text may include login identifiers or connection details.
            log.warn("Local sign-in storage unavailable ({})", failed.getClass().getSimpleName());
            throw new ApiException(CommonErrorCode.SERVICE_UNAVAILABLE, "Sign-in is temporarily unavailable.");
        }
    }

    private Result authenticate(LoginRouting.Target target, String password) {
        var credentials = accounts.find(target);
        if (credentials.isEmpty()) {
            routing.invalidateCached(target);
            return Rejection.INVALID_CREDENTIALS;
        }
        var account = credentials.get();
        if (!account.activated() || account.passwordHash() == null) {
            return Rejection.INVALID_CREDENTIALS;
        }

        UUID providerId = target.location().providerId();
        if (lockout.isLocked(providerId)) {
            return Rejection.ACCOUNT_LOCKED;
        }
        // No DB connection is held during hashing. Recheck the lock in case concurrent failures reached
        // the threshold while the password was being verified. A valid password never clears the window.
        if (!passwords.matches(password, account.passwordHash())) {
            return lockout.recordFailure(providerId) ? Rejection.ACCOUNT_LOCKED : Rejection.INVALID_CREDENTIALS;
        }
        return lockout.isLocked(providerId) ? Rejection.ACCOUNT_LOCKED
                : new Principal(providerId, target.location().shardNo());
    }

    public sealed interface Result permits Principal, Rejection { }

    public record Principal(UUID providerId, int shardNo) implements Result { }

    public enum Rejection implements Result {
        INVALID_CREDENTIALS,
        ACCOUNT_LOCKED
    }
}
