package com.roomscanner.pp.gateway.auth;

import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

/**
 * Decrypts and checks a PP access token (PP-LOGIN-M01).
 *
 * <p>Token format agreed with account-service: compact JWE, {@code alg=dir}, {@code enc=A256GCM}, key =
 * base64-decoded {@code JWE_ENCRYPTION_KEY} (32 bytes). Claims: {@code sub} = provider ID, {@code jti} = token
 * ID (used for revocation), {@code exp}, {@code iat}.
 */
public class JweTokenVerifier {

    private final DirectDecrypter decrypter;
    private final Clock clock;

    public JweTokenVerifier(String base64Key, Clock clock) {
        this.decrypter = decrypter(base64Key);
        this.clock = clock;
    }

    public AccessToken verify(String compact) {
        try {
            EncryptedJWT jwt = EncryptedJWT.parse(compact);
            if (!JWEAlgorithm.DIR.equals(jwt.getHeader().getAlgorithm())
                    || !EncryptionMethod.A256GCM.equals(jwt.getHeader().getEncryptionMethod())) {
                throw new InvalidTokenException("unsupported token algorithm");
            }
            jwt.decrypt(decrypter);
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date exp = claims.getExpirationTime();
            if (exp == null || !exp.toInstant().isAfter(Instant.now(clock))) {
                throw new InvalidTokenException("token expired");
            }
            if (claims.getSubject() == null || claims.getJWTID() == null) {
                throw new InvalidTokenException("token lacks sub or jti");
            }
            return new AccessToken(claims.getSubject(), claims.getJWTID(), exp.toInstant());
        } catch (ParseException | JOSEException e) {
            throw new InvalidTokenException("token cannot be decrypted", e);
        }
    }

    private static DirectDecrypter decrypter(String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            throw new IllegalStateException("JWE_ENCRYPTION_KEY is not set but pp.gateway.auth.enabled=true");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("JWE_ENCRYPTION_KEY is not valid base64 (openssl rand -base64 32)", e);
        }
        if (key.length != 32) {
            throw new IllegalStateException("JWE_ENCRYPTION_KEY must be 32 bytes (256 bits), got " + key.length);
        }
        try {
            return new DirectDecrypter(key);
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
