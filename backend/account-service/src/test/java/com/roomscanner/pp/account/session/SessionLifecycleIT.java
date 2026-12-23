package com.roomscanner.pp.account.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import com.roomscanner.pp.account.AuthRedisTestContainer;
import com.roomscanner.pp.account.activation.ActivationService;
import com.roomscanner.pp.account.registration.LocalRegistration;
import com.roomscanner.pp.account.registration.RegistrationService;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = "pp.sessions.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class SessionLifecycleIT {

    private static final String ORIGIN = "http://localhost:5173";
    private static final String PASSWORD = "Provider42!";
    private static final byte[] TEST_KEY = new byte[32];

    @Container
    @SuppressWarnings("resource") // Testcontainers owns the lifecycle.
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @Container
    @SuppressWarnings("resource") // Testcontainers owns the lifecycle.
    static final GenericContainer<?> REDIS = AuthRedisTestContainer.create();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("ACCOUNT_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("ACCOUNT_DB_USER", POSTGRES::getUsername);
        registry.add("ACCOUNT_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> AuthRedisTestContainer.ACCOUNT_PASSWORD);
        registry.add("pp.sessions.encryption-key", () -> Base64.getEncoder().encodeToString(TEST_KEY));
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired RegistrationService registration;
    @Autowired ActivationService activation;
    @Autowired StringRedisTemplate redis;
    @Autowired ProviderSessions sessions;

    @Test
    void localLoginRequiresActivationAndIssuesSameIdentityThroughBothIdentifiers() throws Exception {
        String email = "session-local@example.com";
        String phone = "+6501234581";
        var pending = registration.register(new LocalRegistration(email, phone, "VN", "Room Co", "12 Main St",
                PASSWORD, PASSWORD));

        for (String identifier : new String[] {email, phone}) {
            login(identifier, PASSWORD).andExpect(status().isUnauthorized())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        }
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isTrue();
        for (String identifier : new String[] {" SESSION-LOCAL@EXAMPLE.COM ", phone}) {
            MvcResult result = login(identifier, PASSWORD).andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.refreshToken").doesNotExist()).andReturn();
            var identity = claims(access(result));
            assertThat(identity.getSubject()).isEqualTo(pending.providerId().toString());
            assertThat(identity.getStringClaim("role")).isEqualTo("PROVIDER");
            assertThat(identity.getClaim("google_sub")).isNull();
            assertThat(Duration.between(identity.getIssueTime().toInstant(), identity.getExpirationTime().toInstant()))
                    .isEqualTo(Duration.ofMinutes(15));

            assertThat(setCookie(result)).contains("Path=/auth", "Secure", "HttpOnly", "SameSite=Lax", "Max-Age=604800")
                    .doesNotContain("Domain=");
            String credential = cookie(result).getValue();
            String key = refreshKey(credential);
            assertThat(redis.opsForValue().get(key)).isNotNull().doesNotContain(credential, access(result));
            assertThat(redis.getExpire(key, TimeUnit.SECONDS)).isBetween(604_790L, 604_800L);
        }
    }

    @Test
    void profileReturnsTheSignedInProvidersOwnAccountWithoutSecrets() throws Exception {
        var pending = registration.register(new LocalRegistration("session-me@example.com", "+6501234589", "VN",
                "Room Co", "12 Main St", PASSWORD, PASSWORD));
        String id = pending.providerId().toString();
        mvc.perform(get("/accounts/me").header("X-Provider-Id", id)).andExpect(status().isUnauthorized());
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isTrue();

        MvcResult result = mvc.perform(get("/accounts/me").header("X-Provider-Id", id)).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.providerId").value(id))
                .andExpect(jsonPath("$.email").value("session-me@example.com"))
                .andExpect(jsonPath("$.phone").value("+6501234589"))
                .andExpect(jsonPath("$.countryOfResidence").value("VN"))
                .andExpect(jsonPath("$.displayName").value("Room Co"))
                .andExpect(jsonPath("$.authProvider").value("LOCAL")).andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContainIgnoringCase("password");

        mvc.perform(get("/accounts/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/accounts/me").header("X-Provider-Id", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void lockedLoginDoesNotSetACookieOrDiscloseTheLock() throws Exception {
        String email = "session-locked@example.com";
        String phone = "+6501234582";
        var pending = registration.register(new LocalRegistration(email, phone, "VN", "Room Co", "12 Main St",
                PASSWORD, PASSWORD));
        assertThat(activation.confirm(pending.shardNo(), pending.activationToken())).isTrue();
        for (String identifier : new String[] {email, phone, email, phone, email}) {
            login(identifier, "Wrong password!").andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.message").value("Invalid sign-in credentials."));
        }
        for (String identifier : new String[] {email, phone}) {
            login(identifier, PASSWORD).andExpect(status().isUnauthorized())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                    .andExpect(jsonPath("$.error.message").value("Invalid sign-in credentials."));
        }
    }

    @Test
    void rotatesRejectsReplayAndRevokesAccessOnRefreshAndLogout() throws Exception {
        var first = sessions.startLocal(UUID.randomUUID());
        var firstClaims = claims(first.accessToken());
        Cookie original = new Cookie(ProviderSessions.REFRESH_COOKIE, first.refreshCookie().getValue());

        var refreshed = mvc.perform(post("/auth/refresh").header(HttpHeaders.ORIGIN, ORIGIN).cookie(original))
                .andExpect(status().isOk()).andReturn();
        var secondClaims = claims(access(refreshed));
        Cookie current = cookie(refreshed);
        assertThat(current.getValue()).isNotEqualTo(original.getValue());
        assertThat(secondClaims.getSubject()).isEqualTo(firstClaims.getSubject());
        assertThat(secondClaims.getJWTID()).isNotEqualTo(firstClaims.getJWTID());
        assertRevokedThroughExpiry(firstClaims);
        mvc.perform(post("/auth/refresh").header(HttpHeaders.ORIGIN, ORIGIN).cookie(original))
                .andExpect(status().isUnauthorized()).andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        var logout = mvc.perform(post("/auth/logout").header(HttpHeaders.ORIGIN, ORIGIN).cookie(current))
                .andExpect(status().isNoContent()).andReturn();
        assertThat(setCookie(logout)).contains("Path=/auth", "Max-Age=0", "Secure", "HttpOnly", "SameSite=Lax");
        assertRevokedThroughExpiry(secondClaims);
        assertThat(redis.hasKey(refreshKey(current.getValue()))).isFalse();
        mvc.perform(post("/auth/refresh").header(HttpHeaders.ORIGIN, ORIGIN).cookie(current))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiresRefreshSessionsAndDoesNotChangeStateFromUntrustedOrigins() throws Exception {
        var first = sessions.startLocal(UUID.randomUUID());
        String value = first.refreshCookie().getValue();
        Cookie cookie = new Cookie(ProviderSessions.REFRESH_COOKIE, value);
        String key = refreshKey(value);
        String before = redis.opsForValue().get(key);
        mvc.perform(post("/auth/refresh").header(HttpHeaders.ORIGIN, "https://other.example").cookie(cookie))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        mvc.perform(post("/auth/logout").cookie(cookie)).andExpect(status().isForbidden());
        assertThat(redis.opsForValue().get(key)).isEqualTo(before);
        redis.expire(key, Duration.ofMillis(100));
        await().atMost(Duration.ofSeconds(3)).until(() -> !redis.hasKey(key));
        mvc.perform(post("/auth/refresh").header(HttpHeaders.ORIGIN, ORIGIN).cookie(cookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void ambiguousBrowserCookiesAndOriginsLeaveBothSessionsUntouched() throws Exception {
        var first = sessions.startLocal(UUID.randomUUID());
        var second = sessions.startLocal(UUID.randomUUID());
        String one = first.refreshCookie().getValue();
        String two = second.refreshCookie().getValue();
        Cookie firstCookie = new Cookie(ProviderSessions.REFRESH_COOKIE, one);
        Cookie secondCookie = new Cookie(ProviderSessions.REFRESH_COOKIE, two);
        String beforeOne = redis.opsForValue().get(refreshKey(one));
        String beforeTwo = redis.opsForValue().get(refreshKey(two));

        for (String path : new String[] {"/auth/refresh", "/auth/logout"}) {
            mvc.perform(post(path).header(HttpHeaders.ORIGIN, ORIGIN).cookie(firstCookie, secondCookie))
                    .andExpect(status().isUnauthorized()).andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
            mvc.perform(post(path).header(HttpHeaders.ORIGIN, ORIGIN, "https://other.example").cookie(firstCookie))
                    .andExpect(status().isForbidden()).andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        }
        assertThat(redis.opsForValue().get(refreshKey(one))).isEqualTo(beforeOne);
        assertThat(redis.opsForValue().get(refreshKey(two))).isEqualTo(beforeTwo);
    }

    @Test
    void loginIsStrictAndBoundedBeforeAuthentication() throws Exception {
        mvc.perform(post("/auth/login").header(HttpHeaders.ORIGIN, ORIGIN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":123,\"password\":\"example\"}"))
                .andExpect(status().isBadRequest()).andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        mvc.perform(post("/auth/login").header(HttpHeaders.ORIGIN, ORIGIN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"one@example.com\",\"identifier\":\"two@example.com\",\"password\":\"example\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/auth/login").header(HttpHeaders.ORIGIN, ORIGIN).contentType(MediaType.APPLICATION_JSON)
                .content(" ".repeat(16 * 1024 + 1))).andExpect(status().isPayloadTooLarge());
    }

    @Test
    void competingRotationsHaveOnlyOneWinner() throws Exception {
        var original = sessions.startLocal(UUID.randomUUID());
        String cookie = original.refreshCookie().getValue();
        var start = new CountDownLatch(1);
        try (var threads = Executors.newFixedThreadPool(2)) {
            var first = threads.submit(() -> rotateAfter(start, cookie));
            var second = threads.submit(() -> rotateAfter(start, cookie));
            start.countDown();
            assertThat(new boolean[] {first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void logoutAndRefreshCannotBothSucceedWithTheSameCredential() throws Exception {
        var original = sessions.startLocal(UUID.randomUUID());
        String cookie = original.refreshCookie().getValue();
        var start = new CountDownLatch(1);
        try (var threads = Executors.newFixedThreadPool(2)) {
            var refresh = threads.submit(() -> rotateAfter(start, cookie));
            var logout = threads.submit(() -> {
                start.await();
                try {
                    sessions.logout(cookie);
                    return true;
                } catch (ApiException denied) {
                    assertThat(denied.errorCode()).isEqualTo(CommonErrorCode.UNAUTHORIZED);
                    return false;
                }
            });
            start.countDown();
            assertThat(new boolean[] {refresh.get(10, TimeUnit.SECONDS), logout.get(10, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(true, false);
        }
        assertRevokedThroughExpiry(claims(original.accessToken()));
    }

    @Test
    void verifiedGoogleHandoffUsesTheSameLifecycleAndPreservesIdentityOnRotation() throws Exception {
        UUID provider = UUID.randomUUID();
        var initial = sessions.startGoogle(provider, "verified-test-google-subject");
        var rotated = sessions.refresh(initial.refreshCookie().getValue());
        for (var grant : new ProviderSessions.SessionGrant[] {initial, rotated}) {
            var identity = claims(grant.accessToken());
            assertThat(identity.getSubject()).isEqualTo(provider.toString());
            assertThat(identity.getStringClaim("google_sub")).isEqualTo("verified-test-google-subject");
            assertThat(identity.getStringClaim("role")).isEqualTo("PROVIDER");
            assertThat(grant.refreshCookie().getMaxAge()).isEqualTo(Duration.ofDays(7));
        }
    }

    private boolean rotateAfter(CountDownLatch start, String cookie) throws InterruptedException {
        start.await();
        try {
            sessions.refresh(cookie);
            return true;
        } catch (ApiException denied) {
            assertThat(denied.errorCode()).isEqualTo(CommonErrorCode.UNAUTHORIZED);
            return false;
        }
    }

    private void assertRevokedThroughExpiry(JWTClaimsSet claims) {
        long remaining = Duration.between(Instant.now(), claims.getExpirationTime().toInstant()).toMillis();
        assertThat(redis.getExpire("revoked:" + claims.getJWTID(), TimeUnit.MILLISECONDS))
                .isBetween(remaining - 2_000, remaining + 2_000);
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return mvc.perform(post("/auth/login").header(HttpHeaders.ORIGIN, ORIGIN)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                        Map.of("identifier", identifier, "password", password))));
    }

    private String access(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray()).get("accessToken").asText();
    }

    private static JWTClaimsSet claims(String value) throws Exception {
        var token = EncryptedJWT.parse(value);
        token.decrypt(new DirectDecrypter(TEST_KEY));
        return token.getJWTClaimsSet();
    }

    private static String setCookie(MvcResult result) {
        return result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
    }

    private static Cookie cookie(MvcResult result) {
        String pair = setCookie(result).split(";", 2)[0];
        return new Cookie(ProviderSessions.REFRESH_COOKIE, pair.substring(pair.indexOf('=') + 1));
    }

    private static String refreshKey(String cookie) {
        return "refresh:{" + RefreshCredential.parse(cookie).orElseThrow().sessionId() + "}";
    }
}
