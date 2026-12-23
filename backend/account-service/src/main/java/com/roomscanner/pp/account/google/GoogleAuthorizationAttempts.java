package com.roomscanner.pp.account.google;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Shared across account replicas; callbacks consume an attempt before contacting Google. */
@Repository
class GoogleAuthorizationAttempts {

    static final Duration LIFETIME = Duration.ofMinutes(10);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern VALUE = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final Base64.Encoder URL = Base64.getUrlEncoder().withoutPadding();
    private final JdbcTemplate jdbc;
    private final Clock clock;

    GoogleAuthorizationAttempts(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public Start create() {
        String state = randomValue();
        String browser = randomValue();
        String nonce = randomValue();
        String verifier = randomValue();
        var now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.update("""
                DELETE FROM global.provider_google_authorization_attempt WHERE state_digest IN
                    (SELECT state_digest FROM global.provider_google_authorization_attempt WHERE expires_at <= ?
                     ORDER BY expires_at LIMIT 100 FOR UPDATE SKIP LOCKED)
                """, now);
        jdbc.update("""
                INSERT INTO global.provider_google_authorization_attempt
                    (state_digest, browser_digest, nonce, pkce_verifier, expires_at) VALUES (?, ?, ?, ?, ?)
                """, digest(state), digest(browser), nonce, verifier, now.plus(LIFETIME));
        return new Start(state, browser, nonce, URL.encodeToString(sha256(verifier)));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<Consumed> take(String state, String browser) {
        if (!valid(state) || !valid(browser)) {
            return Optional.empty();
        }
        // Retain a valid attempt if a different browser guesses or obtains its public state.
        return jdbc.query("""
                DELETE FROM global.provider_google_authorization_attempt
                WHERE state_digest = ? AND browser_digest = ? AND expires_at > ? RETURNING nonce, pkce_verifier
                """, (row, n) -> new Consumed(row.getString("nonce"), row.getString("pkce_verifier")),
                digest(state), digest(browser), clock.instant().atOffset(ZoneOffset.UTC)).stream().findFirst();
    }

    private static boolean valid(String value) {
        return value != null && value.length() == 43 && VALUE.matcher(value).matches();
    }

    private static String randomValue() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return URL.encodeToString(bytes);
    }

    private static String digest(String value) {
        return HexFormat.of().formatHex(sha256(value));
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    record Start(String state, String browserBinding, String nonce, String codeChallenge) {
        @Override public String toString() { return "GoogleAuthorizationStart[redacted]"; }
    }

    record Consumed(String nonce, String pkceVerifier) {
        @Override public String toString() { return "GoogleAuthorizationAttempt[redacted]"; }
    }
}
