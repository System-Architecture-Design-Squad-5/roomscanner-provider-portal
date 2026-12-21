package com.roomscanner.pp.account.reset;

import com.roomscanner.pp.account.identity.LoginIdentifiers;
import com.roomscanner.pp.account.identity.PasswordHashes;
import com.roomscanner.pp.account.identity.PasswordPolicy;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;

/** Application workflow. HTTP wiring requires a real lockout adapter and the public request limits. */
final class PasswordResetService {

    private static final Logger LOG = LoggerFactory.getLogger(PasswordResetService.class);

    private final PasswordResetRepository repository;
    private final PasswordHashes passwords;
    private final Consumer<PasswordResetRepository.Delivery> delivery;
    private final LockoutCleanup cleanup;

    PasswordResetService(PasswordResetRepository repository, PasswordHashes passwords,
            Consumer<PasswordResetRepository.Delivery> delivery, LockoutCleanup cleanup) {
        this.repository = Objects.requireNonNull(repository);
        this.passwords = Objects.requireNonNull(passwords);
        this.delivery = Objects.requireNonNull(delivery);
        this.cleanup = Objects.requireNonNull(cleanup);
    }

    /** The caller returns the same accepted response whether or not delivery was queued. */
    void request(String email) {
        LoginIdentifiers.normalizeEmail(email).flatMap(repository::issue).ifPresent(delivery);
    }

    Result confirm(int shardNo, String ticket, String password, String confirmation) {
        var errors = PasswordPolicy.errors(password, confirmation);
        if (!errors.isEmpty()) {
            throw new ApiException(CommonErrorCode.VALIDATION_ERROR, "Invalid replacement password.", errors);
        }
        if (!repository.isUsable(shardNo, ticket)) {
            return Result.INVALID_LINK;
        }
        var changed = repository.consume(shardNo, ticket, passwords.hash(password));
        if (changed.isEmpty()) {
            return Result.INVALID_LINK;
        }
        try {
            cleanup.clear(changed.get());
            return Result.PASSWORD_CHANGED;
        } catch (DataAccessException unavailable) {
            // The password is committed; do not claim the lock cleared or blindly retry an uncertain delete.
            LOG.warn("Password reset committed but lockout cleanup was not confirmed");
            return Result.PASSWORD_CHANGED_UNLOCK_UNCONFIRMED;
        }
    }

    @FunctionalInterface
    interface LockoutCleanup {
        /** Clears the #257 lock and failure window, or throws DataAccessException if unconfirmed. */
        void clear(UUID providerId);
    }

    enum Result {
        INVALID_LINK, PASSWORD_CHANGED, PASSWORD_CHANGED_UNLOCK_UNCONFIRMED
    }
}
