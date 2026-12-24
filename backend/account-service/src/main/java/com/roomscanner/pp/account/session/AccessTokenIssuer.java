package com.roomscanner.pp.account.session;

import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.crypto.DirectEncrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.Objects;
import java.util.UUID;

/** Issues the application access token understood by the API gateway. It does not authenticate providers. */
public final class AccessTokenIssuer {

    private static final Duration LIFETIME = Duration.ofMinutes(15);
    private static final JWEHeader HEADER = new JWEHeader(JWEAlgorithm.DIR, EncryptionMethod.A256GCM);
    private static final String PROVIDER_ROLE = "PROVIDER";

    private final DirectEncrypter encrypter;
    private final Clock clock;

    AccessTokenIssuer(String base64Key, Clock clock) {
        this.encrypter = encrypter(base64Key);
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Issues one token for a provider the caller has already authenticated. The role is set by this service. */
    public IssuedAccessToken issueForProvider(UUID providerId) {
        return issue(providerId, null);
    }

    IssuedAccessToken issueForGoogleProvider(UUID providerId, String googleSubject) {
        return issue(providerId, Objects.requireNonNull(googleSubject, "Google subject is required"));
    }

    private IssuedAccessToken issue(UUID providerId, String googleSubject) {
        Objects.requireNonNull(providerId, "Provider ID is required");
        // Match JWT NumericDate precision so expiry metadata and the serialized claim agree.
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plus(LIFETIME);
        String tokenId = UUID.randomUUID().toString();
        var claims = new JWTClaimsSet.Builder()
                .subject(providerId.toString())
                .jwtID(tokenId)
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(expiresAt))
                .claim("role", PROVIDER_ROLE);
        if (googleSubject != null) {
            claims.claim("google_sub", googleSubject);
        }
        var token = new EncryptedJWT(HEADER, claims.build());
        try {
            token.encrypt(encrypter);
            return new IssuedAccessToken(token.serialize(), tokenId, expiresAt);
        } catch (JOSEException failed) {
            throw new IllegalStateException("Unable to issue an application access token", failed);
        }
    }

    private static DirectEncrypter encrypter(String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            throw new IllegalStateException("JWE_ENCRYPTION_KEY is required when account sessions are enabled");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException invalidBase64) {
            throw new IllegalStateException("JWE_ENCRYPTION_KEY must be valid Base64");
        }
        if (key.length != 32) {
            throw new IllegalStateException("JWE_ENCRYPTION_KEY must decode to 32 bytes");
        }
        try {
            return new DirectEncrypter(key);
        } catch (JOSEException failed) {
            throw new IllegalStateException("Unable to configure the application access-token issuer", failed);
        }
    }

    /** Internal result; token ID and expiry are kept separately for session bookkeeping. */
    public record IssuedAccessToken(String value, String tokenId, Instant expiresAt) {
        @Override
        public String toString() {
            return "IssuedAccessToken[redacted]";
        }
    }
}
