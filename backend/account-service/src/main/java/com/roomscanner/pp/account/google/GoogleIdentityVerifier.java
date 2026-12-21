package com.roomscanner.pp.account.google;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.web.client.RestTemplate;

/** Trust boundary between a Google ID token and provider onboarding. This component does not issue sessions. */
final class GoogleIdentityVerifier {

    private static final String JWKS = "https://www.googleapis.com/oauth2/v3/certs";
    private static final Duration CLOCK_SKEW = Duration.ofSeconds(60);
    private static final int MAX_ID_TOKEN_LENGTH = 16_384;

    private final JwtDecoder decoder;

    static GoogleIdentityVerifier forClient(String clientId) {
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(3));
        requests.setReadTimeout(Duration.ofSeconds(5));
        return new GoogleIdentityVerifier(NimbusJwtDecoder.withJwkSetUri(JWKS)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .restOperations(new RestTemplate(requests)).build(), clientId, Clock.systemUTC());
    }

    GoogleIdentityVerifier(NimbusJwtDecoder decoder, String clientId, Clock clock) {
        if (clientId == null || clientId.isBlank()) {
            throw new IllegalArgumentException("Google OAuth client ID is required");
        }
        var timestamps = new JwtTimestampValidator(CLOCK_SKEW);
        timestamps.setClock(clock);
        decoder.setJwtValidator(jwt -> {
            if (!validIdentityClaims(jwt, clientId, clock)) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
            }
            return timestamps.validate(jwt);
        });
        this.decoder = decoder;
    }

    /**
     * The caller must retrieve the nonce from its own one-time authorization state, not the callback payload.
     * Invalid tokens return empty. Decoder infrastructure errors are not treated as bad credentials.
     */
    Optional<VerifiedIdentity> verify(String idToken, String expectedNonce) {
        if (expectedNonce == null || expectedNonce.isBlank()) {
            throw new IllegalArgumentException("A server-owned Google authorization nonce is required");
        }
        if (idToken == null || idToken.length() > MAX_ID_TOKEN_LENGTH || idToken.isBlank()) {
            return Optional.empty();
        }
        try {
            Jwt jwt = decoder.decode(idToken);
            if (!expectedNonce.equals(jwt.getClaims().get("nonce"))) {
                return Optional.empty();
            }
            return Optional.of(new VerifiedIdentity(jwt.getSubject(), jwt.getClaimAsString("email")));
        } catch (BadJwtException invalid) {
            return Optional.empty();
        }
    }

    private static boolean validIdentityClaims(Jwt jwt, String clientId, Clock clock) {
        Object issuer = jwt.getClaims().get("iss");
        List<String> audiences = jwt.getAudience();
        Object authorizedParty = jwt.getClaims().get("azp");
        return ("https://accounts.google.com".equals(issuer) || "accounts.google.com".equals(issuer))
                && audiences != null && audiences.contains(clientId)
                && (authorizedParty == null ? audiences.size() == 1 : clientId.equals(authorizedParty))
                && jwt.getIssuedAt() != null && !jwt.getIssuedAt().isAfter(clock.instant().plus(CLOCK_SKEW))
                && jwt.getExpiresAt() != null && jwt.getExpiresAt().isAfter(jwt.getIssuedAt())
                && jwt.getClaims().get("sub") instanceof String subject && !subject.isBlank() && subject.length() <= 255
                && jwt.getClaims().get("email") instanceof String email && !email.isBlank()
                && Boolean.TRUE.equals(jwt.getClaims().get("email_verified"));
    }

    /** The stable Google subject, not email, is the external account identity. */
    record VerifiedIdentity(String subject, String email) {
        VerifiedIdentity {
            Objects.requireNonNull(subject);
            Objects.requireNonNull(email);
        }

        @Override
        public String toString() {
            return "VerifiedIdentity[redacted]";
        }
    }
}
