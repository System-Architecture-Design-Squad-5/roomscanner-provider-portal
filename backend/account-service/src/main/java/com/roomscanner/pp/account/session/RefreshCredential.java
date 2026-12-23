package com.roomscanner.pp.account.session;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/** Opaque refresh credential; the session ID selects a record but is not sufficient to authenticate it. */
record RefreshCredential(UUID sessionId, String value) {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern FORMAT = Pattern.compile("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.[A-Za-z0-9_-]{43}");
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();

    static RefreshCredential issue(UUID sessionId) {
        byte[] secret = new byte[32];
        RANDOM.nextBytes(secret);
        return new RefreshCredential(sessionId, sessionId + "." + BASE64.encodeToString(secret));
    }

    static Optional<RefreshCredential> parse(String input) {
        if (input == null || input.length() != 80 || !FORMAT.matcher(input).matches()) {
            return Optional.empty();
        }
        return Optional.of(new RefreshCredential(UUID.fromString(input.substring(0, 36)), input));
    }

    String digest() {
        try {
            return BASE64.encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is not available", impossible);
        }
    }

    boolean matchesDigest(String digest) {
        return MessageDigest.isEqual(digest().getBytes(StandardCharsets.US_ASCII),
                digest.getBytes(StandardCharsets.US_ASCII));
    }

    @Override
    public String toString() {
        return "RefreshCredential[redacted]";
    }
}
