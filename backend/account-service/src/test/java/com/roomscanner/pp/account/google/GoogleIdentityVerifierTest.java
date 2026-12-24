package com.roomscanner.pp.account.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

class GoogleIdentityVerifierTest {

    private static final Instant NOW = Instant.parse("2026-11-30T09:00:00Z");
    private static final String CLIENT = "portal-test-client";
    private static final String NONCE = "server-issued-per-attempt-nonce";
    private static final KeyPair TRUSTED = keyPair();

    private final GoogleIdentityVerifier verifier = new GoogleIdentityVerifier(
            NimbusJwtDecoder.withPublicKey((RSAPublicKey) TRUSTED.getPublic()).build(),
            CLIENT, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void acceptsGoogleIdentityAndRetainsTheStableSubject() throws Exception {
        var expected = new GoogleIdentityVerifier.VerifiedIdentity("google-subject", "provider+example@example.test");
        assertThat(verifier.verify(signed(claims(), TRUSTED), NONCE)).contains(expected);
        assertThat(verifier.verify(signed(claims().issuer("accounts.google.com"), TRUSTED), NONCE)).contains(expected);
        assertThat(expected.toString()).doesNotContain(expected.subject(), expected.email());
    }

    @Test
    void rejectsUnverifiedEmailInvalidIssuerAudienceAndAuthorizedParty() throws Exception {
        rejects(claims().claim("email_verified", false));
        rejects(claims().issuer("https://example.test"));
        rejects(claims().audience("other-client"));
        rejects(claims().claim("azp", "other-client"));
        rejects(claims().audience(List.of(CLIENT, "other-client")));
        rejects(claims().subject(""));
        assertThat(verifier.verify(signed(claims().audience(List.of(CLIENT, "other-client"))
                .claim("azp", CLIENT), TRUSTED), NONCE)).isPresent();
    }

    @Test
    void rejectsExpiredMissingExpiryAndFutureIssuedTokens() throws Exception {
        rejects(claims().issueTime(Date.from(NOW.minusSeconds(300))).expirationTime(Date.from(NOW.minusSeconds(120))));
        rejects(claims().expirationTime(null));
        rejects(claims().issueTime(Date.from(NOW.plusSeconds(120))));
    }

    @Test
    void rejectsInvalidSignaturesMalformedTokensAndWrongOrMissingNonces() throws Exception {
        assertThat(verifier.verify(signed(claims(), keyPair()), NONCE)).isEmpty();
        assertThat(verifier.verify("not an ID token", NONCE)).isEmpty();
        assertThat(verifier.verify(signed(claims(), TRUSTED), "different-server-nonce")).isEmpty();
        rejects(claims().claim("nonce", null));
        assertThatIllegalArgumentException().isThrownBy(() -> verifier.verify("id-token", null));
    }

    private void rejects(JWTClaimsSet.Builder claims) throws Exception {
        assertThat(verifier.verify(signed(claims, TRUSTED), NONCE)).isEmpty();
    }

    private static JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder().issuer("https://accounts.google.com").audience(CLIENT)
                .subject("google-subject").claim("email", "provider+example@example.test")
                .claim("email_verified", true).claim("nonce", NONCE)
                .issueTime(Date.from(NOW)).expirationTime(Date.from(NOW.plusSeconds(300)));
    }

    private static String signed(JWTClaimsSet.Builder claims, KeyPair pair) throws Exception {
        var token = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims.build());
        token.sign(new RSASSASigner(pair.getPrivate()));
        return token.serialize();
    }

    private static KeyPair keyPair() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
