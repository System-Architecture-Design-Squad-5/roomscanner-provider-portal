package com.roomscanner.pp.account.reset;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

/** A reset link is distinct from activation credentials and never stores its raw value. */
final class PasswordResetTokens {

    private static final String PREFIX = "pr1_";
    private static final Pattern FORMAT = Pattern.compile(PREFIX + "[A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordResetTokens() {
    }

    static Issued issue() {
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String value = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        return new Issued(value, sha256(value));
    }

    static Optional<String> digest(String value) {
        if (value == null || value.length() != PREFIX.length() + 43 || !FORMAT.matcher(value).matches()) {
            return Optional.empty();
        }
        return Optional.of(sha256(value));
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    record Issued(String value, String digest) {
        @Override
        public String toString() {
            return "IssuedPasswordReset[redacted]";
        }
    }
}
