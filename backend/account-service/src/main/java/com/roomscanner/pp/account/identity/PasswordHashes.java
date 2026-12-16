package com.roomscanner.pp.account.identity;

import java.util.regex.Pattern;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

public final class PasswordHashes {

    private static final int MEMORY_KIB = 19 * 1024;
    private static final int ITERATIONS = 2;
    private static final int PARALLELISM = 1;
    private static final Argon2PasswordEncoder ENCODER = new Argon2PasswordEncoder(
            16, 32, PARALLELISM, MEMORY_KIB, ITERATIONS);
    // Bound the verification cost before the encoder reads parameters from the stored hash.
    private static final Pattern SUPPORTED_HASH = Pattern.compile(
            Pattern.quote("$argon2id$v=19$m=" + MEMORY_KIB + ",t=" + ITERATIONS + ",p=" + PARALLELISM + "$")
                    + "[A-Za-z0-9+/]{22}\\$[A-Za-z0-9+/]{43}");

    private PasswordHashes() {
    }

    public static String hash(String password) {
        return ENCODER.encode(password);
    }

    public static boolean matches(String password, String storedHash) {
        return password != null && storedHash != null && SUPPORTED_HASH.matcher(storedHash).matches()
                && ENCODER.matches(password, storedHash);
    }
}
