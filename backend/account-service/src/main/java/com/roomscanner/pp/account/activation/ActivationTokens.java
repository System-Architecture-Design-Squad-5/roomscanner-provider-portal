package com.roomscanner.pp.account.activation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/** Prepares opaque credentials for activation links and digest-based lookup. */
public final class ActivationTokens {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration LIFETIME = Duration.ofHours(24);

    private ActivationTokens() {
    }

    /**
     * Generates an independent 256-bit token and encodes it for use in a URL.
     *
     * @param now start of the token's validity window
     * @return the token for delivery and the digest and expiry for storage
     */
    public static Issued issue(Instant now) {
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        return new Issued(token, digest(token), now.plus(LIFETIME));
    }

    /**
     * Derives the lookup key from the token string without decoding its Base64url bytes.
     *
     * @param token exact token value as issued or received from the link
     * @return lowercase hexadecimal SHA-256 digest
     */
    public static String digest(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    /**
     * Internal token material; persist only the digest and expiry.
     *
     * @param value secret that goes in the activation link
     * @param digest key for finding the token at redemption
     * @param expiresAt deadline for redeeming the token
     */
    public record Issued(String value, String digest, Instant expiresAt) {
        @Override
        public String toString() {
            return "IssuedActivationToken[redacted]";
        }
    }
}
