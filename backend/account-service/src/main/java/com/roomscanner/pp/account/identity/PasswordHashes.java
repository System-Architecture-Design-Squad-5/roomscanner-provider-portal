package com.roomscanner.pp.account.identity;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Shared Argon2id format and per-instance work limit for registration and local sign-in. */
@Component
public final class PasswordHashes {

    /** Work limit on plaintext input, counted in UTF-16 code units for both hashing and verification. */
    public static final int MAX_PASSWORD_LENGTH = 256;

    private static final int MEMORY_KIB = 19 * 1024;
    private static final int ITERATIONS = 2;
    private static final int PARALLELISM = 1;
    // Bound the verification cost before the encoder reads parameters from the stored hash.
    private static final Pattern SUPPORTED_HASH = Pattern.compile(
            Pattern.quote("$argon2id$v=19$m=" + MEMORY_KIB + ",t=" + ITERATIONS + ",p=" + PARALLELISM + "$")
                    + "[A-Za-z0-9+/]{22}\\$[A-Za-z0-9+/]{43}");

    private final PasswordEncoder encoder;
    private final Semaphore slots = new Semaphore(2);

    public PasswordHashes() {
        this(new Argon2PasswordEncoder(16, 32, PARALLELISM, MEMORY_KIB, ITERATIONS));
    }

    PasswordHashes(PasswordEncoder encoder) {
        this.encoder = encoder;
    }

    /**
     * Encodes a password with a fresh salt so equal passwords do not share the same stored value.
     *
     * @param password validated plaintext password, preserved exactly as submitted
     * @return self-contained Argon2id hash, including its salt and work factors
     * @throws IllegalArgumentException if the password is absent or too long
     * @throws ApiException if both password work slots are occupied
     */
    public String hash(String password) {
        if (password == null || password.length() > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must be validated before hashing");
        }
        return withSlot(() -> encoder.encode(password));
    }

    /**
     * Verifies the password with the stored salt and work factors without changing the stored hash.
     *
     * @param password plaintext password to check
     * @param storedHash encoded hash from the account record
     * @return whether the password matches; false for absent or unsupported inputs
     * @throws ApiException if verification is needed but both password work slots are occupied
     */
    public boolean matches(String password, String storedHash) {
        return password != null && password.length() <= MAX_PASSWORD_LENGTH && storedHash != null
                && SUPPORTED_HASH.matcher(storedHash).matches() && withSlot(() -> encoder.matches(password, storedHash));
    }

    private <T> T withSlot(Supplier<T> operation) {
        if (!slots.tryAcquire()) {
            throw new ApiException(CommonErrorCode.RATE_LIMITED, "Password processing is busy. Please retry.")
                    .with("retryAfterSeconds", 1);
        }
        try {
            return operation.get();
        } finally {
            slots.release();
        }
    }
}
