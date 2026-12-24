package com.roomscanner.pp.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.crypto.DirectEncrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import com.roomscanner.pp.gateway.auth.RevocationChecker;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import reactor.core.publisher.Mono;

/** The token check switched on: JWE {@code dir} + {@code A256GCM}, revocation on Auth Redis. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayAuthIT extends GatewayTestSupport {

    static final byte[] KEY = new byte[32];

    static {
        new SecureRandom().nextBytes(KEY);
    }

    @MockitoSpyBean RevocationChecker revocation;

    @DynamicPropertySource
    static void auth(DynamicPropertyRegistry registry) {
        registry.add("pp.gateway.auth.enabled", () -> "true");
        registry.add("pp.gateway.auth.encryption-key", () -> Base64.getEncoder().encodeToString(KEY));
    }

    static String token(String providerId, String jti, Instant expiresAt) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(providerId).jwtID(jti).issueTime(new Date()).expirationTime(Date.from(expiresAt)).build();
        EncryptedJWT jwt = new EncryptedJWT(new JWEHeader(JWEAlgorithm.DIR, EncryptionMethod.A256GCM), claims);
        jwt.encrypt(new DirectEncrypter(KEY));
        return jwt.serialize();
    }

    @Test
    void validTokenForwardsTheProviderId() throws Exception {
        String provider = UUID.randomUUID().toString();
        client.get().uri("/bookings/ping")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(provider, "jti-1", Instant.now().plusSeconds(900)))
                .header(GatewayHeaders.PROVIDER_ID, "spoofed")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.provider").isEqualTo(provider);
    }

    @Test
    void authenticatedQuotaIsSharedAcrossRoutesButNotAcrossProviders() throws Exception {
        String first = "Bearer " + token(UUID.randomUUID().toString(), "quota-one", Instant.now().plusSeconds(900));
        String second = "Bearer " + token(UUID.randomUUID().toString(), "quota-two", Instant.now().plusSeconds(900));
        for (int i = 0; i < 100; i++) {
            client.get().uri(i % 2 == 0 ? "/bookings/ping" : "/accounts/ping")
                    .header(HttpHeaders.AUTHORIZATION, first).exchange().expectStatus().isOk().expectBody();
        }
        client.get().uri("/rooms/ping").header(HttpHeaders.AUTHORIZATION, first).exchange()
                .expectStatus().isEqualTo(429)
                .expectHeader().valuesMatch(HttpHeaders.RETRY_AFTER, "[1-9]|[1-5][0-9]|60").expectBody();
        client.get().uri("/rooms/ping").header(HttpHeaders.AUTHORIZATION, second).exchange()
                .expectStatus().isOk().expectHeader().valueEquals("X-RateLimit-Remaining", "99").expectBody();
    }

    @Test
    void missingTokenIs401InTheStandardFormat() {
        client.get().uri("/bookings/ping").exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.error.code").isEqualTo("UNAUTHORIZED")
                .jsonPath("$.error.httpStatus").isEqualTo(401)
                .jsonPath("$.error.requestId").exists();
    }

    @Test
    void expiredOrForgedTokensAre401() throws Exception {
        client.get().uri("/bookings/ping")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("p1", "jti-2", Instant.now().minusSeconds(1)))
                .exchange().expectStatus().isUnauthorized();
        client.get().uri("/bookings/ping")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-token")
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void revokedTokenIs401() throws Exception {
        REDIS.execInContainer("redis-cli", "SET", "revoked:jti-3", "1");
        client.get().uri("/bookings/ping")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("p1", "jti-3", Instant.now().plusSeconds(900)))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void registrationAndActivationArePublicAndActivationHasItsOwnIpLimit() {
        client.post().uri("/auth/register").exchange().expectStatus().isAccepted();
        for (int i = 0; i < 5; i++) {
            client.post().uri("/auth/activate/confirm").exchange().expectStatus().isNoContent();
            client.post().uri("/auth/activate/resend").exchange().expectStatus().isAccepted();
        }
        client.post().uri("/auth/activate/resend").exchange().expectStatus().isEqualTo(429)
                .expectHeader().exists(HttpHeaders.RETRY_AFTER);
        client.post().uri("/auth/register").exchange().expectStatus().isAccepted();
    }

    @Test
    void cookieBasedSessionEndpointsDoNotRequireAnAccessTokenAtTheGateway() {
        client.post().uri("/auth/login").exchange().expectStatus().isOk();
        client.post().uri("/auth/refresh").exchange().expectStatus().isOk();
        client.post().uri("/auth/logout").exchange().expectStatus().isNoContent();
    }

    @Test
    void googleSignInIsPublicAndSharesTheLoginIpLimit() {
        for (String path : new String[] {"/auth/sso/start", "/auth/sso", "/auth/sso/register"}) {
            client.post().uri(path).exchange().expectStatus().isOk();
        }
        for (int i = 0; i < 17; i++) {
            client.post().uri("/auth/login").exchange().expectStatus().isOk();
        }
        client.post().uri("/auth/sso/start").exchange().expectStatus().isEqualTo(429)
                .expectHeader().exists(HttpHeaders.RETRY_AFTER);
    }

    @Test
    void failingGoogleSignInDoesNotStopLocalLogin() {
        SSO_STATUS.set(503);
        for (int i = 0; i < 10; i++) {
            client.post().uri("/auth/sso").exchange().expectStatus().isEqualTo(503);
        }
        assertThat(circuitBreakers.getCircuitBreakerRegistry().circuitBreaker("sso").getState())
                .isEqualTo(CircuitBreaker.State.OPEN);
        client.post().uri("/auth/login").exchange().expectStatus().isOk();
    }

    @Test
    void unavailableRevocationStateFailsClosedWithServiceUnavailable() throws Exception {
        doReturn(Mono.error(new IllegalStateException("Test Redis outage")))
                .when(revocation).isRevoked("jti-outage");
        client.get().uri("/bookings/ping")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("p1", "jti-outage", Instant.now().plusSeconds(900)))
                .exchange().expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.error.code").isEqualTo("SERVICE_UNAVAILABLE");
    }
}
