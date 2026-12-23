package com.roomscanner.pp.account.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jwt.EncryptedJWT;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessTokenIssuerTest {

    private static final byte[] TEST_KEY = new byte[32]; // Test-only fixture, not a deployment key.
    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00.875Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private final AccessTokenIssuer issuer = new AccessTokenIssuer(Base64.getEncoder().encodeToString(TEST_KEY), CLOCK);

    @Test
    void issuesGatewayFormatWithProviderIdentityAndFifteenMinuteLifetime() throws Exception {
        UUID providerId = UUID.randomUUID();
        var issued = issuer.issueForProvider(providerId);
        var token = EncryptedJWT.parse(issued.value());
        assertThat(token.getHeader().getAlgorithm()).isEqualTo(JWEAlgorithm.DIR);
        assertThat(token.getHeader().getEncryptionMethod()).isEqualTo(EncryptionMethod.A256GCM);
        token.decrypt(new DirectDecrypter(TEST_KEY));

        var claims = token.getJWTClaimsSet();
        assertThat(claims.getClaims()).containsOnlyKeys("sub", "jti", "iat", "exp", "role");
        assertThat(claims.getSubject()).isEqualTo(providerId.toString());
        assertThat(claims.getJWTID()).isEqualTo(issued.tokenId());
        assertThat(claims.getStringClaim("role")).isEqualTo("PROVIDER");
        Instant issuedAt = claims.getIssueTime().toInstant();
        assertThat(issuedAt).isEqualTo(Instant.parse("2026-12-20T12:00:00Z"));
        assertThat(claims.getExpirationTime().toInstant()).isEqualTo(issued.expiresAt());
        assertThat(Duration.between(issuedAt, issued.expiresAt())).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void issuesDistinctIdsAndDoesNotPutTheCredentialInItsStringRepresentation() {
        UUID providerId = UUID.randomUUID();
        var first = issuer.issueForProvider(providerId);
        var second = issuer.issueForProvider(providerId);
        assertThat(first.tokenId()).isNotEqualTo(second.tokenId());
        assertThat(first.value()).isNotEqualTo(second.value());
        assertThat(first.toString()).doesNotContain(first.value());
    }

    @Test
    void rejectsMissingProviderIdentity() {
        assertThatThrownBy(() -> issuer.issueForProvider(null)).isInstanceOf(NullPointerException.class);
    }
}
