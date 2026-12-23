package com.roomscanner.pp.account.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.roomscanner.pp.account.AuthRedisTestContainer;
import com.roomscanner.pp.account.google.GoogleIdentityVerifier.VerifiedIdentity;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The browser's Google flow over HTTP. Google's token endpoint and signature check are stand-ins. */
@SpringBootTest(properties = "pp.sessions.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class GoogleSsoIT {

    private static final String ORIGIN = "http://localhost:5173";
    private static final String BINDING = "__Secure-pp_google";
    private static final byte[] TEST_KEY = new byte[32];
    private static final GoogleIdentityVerifier VERIFIER = mock(GoogleIdentityVerifier.class);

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

    @TestConfiguration
    static class StandInGoogle {
        @Bean
        @Primary
        GoogleSignIn standInGoogleSignIn(GoogleAuthorizationAttempts attempts, GoogleOnboarding onboarding) {
            RestClient.Builder rest = RestClient.builder();
            MockRestServiceServer.bindTo(rest).build()
                    .expect(ExpectedCount.manyTimes(), requestTo("https://oauth2.googleapis.com/token"))
                    .andRespond(withSuccess("{\"id_token\":\"id-token\"}", MediaType.APPLICATION_JSON));
            return new GoogleSignIn(new GoogleAuthorizationFlow(attempts, onboarding, VERIFIER, rest.build(), "client-id",
                    "test-secret", URI.create(ORIGIN + "/sso/callback")), onboarding);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test
    void newAccountSuppliesMissingFieldsThenEveryGoogleSignInReachesTheSameAccount() throws Exception {
        google("subject-new", "New.Provider@example.com");

        MvcResult callback = callback(start()).andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.email").value("new.provider@example.com"))
                .andExpect(jsonPath("$.missingFields.length()").value(4)).andReturn();
        assertThat(callback.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).singleElement().asString()
                .startsWith(BINDING + "=;").contains("Max-Age=0");
        String ticket = body(callback).get("signUpToken").asText();

        register(ticket, "+84").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("phone"));
        MvcResult registered = register(ticket, "+84912345678").andExpect(status().isOk()).andReturn();
        var first = claims(registered);
        assertThat(registered.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .contains("HttpOnly", "Secure", "SameSite=Lax", "Path=/auth");
        assertThat(first).containsEntry("google_sub", "subject-new").containsEntry("role", "PROVIDER");

        MvcResult returning = callback(start()).andExpect(status().isOk()).andReturn();
        assertThat(returning.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).hasSize(2);
        assertThat(claims(returning)).containsEntry("sub", first.get("sub"));

        mvc.perform(get("/accounts/me").header("X-Provider-Id", first.get("sub"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.authProvider").value("GOOGLE"))
                .andExpect(jsonPath("$.companyName").value("Room Co"));
        // A Google account must not gain local-password access (PP-REG-U02).
        send("/auth/login", Map.of("identifier", "+84912345678", "password", "Provider42!"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void callbackFromAnotherBrowserOrOriginIsRejected() throws Exception {
        google("subject-other", "other@example.com");
        MvcResult mine = start();
        MvcResult theirs = start();
        send("/auth/sso", Map.of("code", "code", "state", state(mine)), binding(theirs))
                .andExpect(status().isUnauthorized());
        send("/auth/sso", Map.of("code", "code", "state", state(mine))).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/sso/start").header(HttpHeaders.ORIGIN, "https://evil.example"))
                .andExpect(status().isForbidden());
    }

    private static void google(String subject, String email) {
        when(VERIFIER.verify(any(), anyString())).thenReturn(Optional.of(new VerifiedIdentity(subject, email)));
    }

    private MvcResult start() throws Exception {
        MvcResult started = mvc.perform(post("/auth/sso/start").header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isOk()).andReturn();
        assertThat(started.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .contains("HttpOnly", "Secure", "SameSite=Lax", "Path=/auth/sso", "Max-Age=600");
        assertThat(started.getResponse().getContentAsString()).doesNotContain(binding(started).getValue());
        return started;
    }

    private ResultActions callback(MvcResult started) throws Exception {
        return send("/auth/sso", Map.of("code", "code", "state", state(started)), binding(started));
    }

    private ResultActions register(String ticket, String phone) throws Exception {
        return send("/auth/sso/register", Map.of("signUpToken", ticket, "phone", phone, "countryOfResidence", "VN",
                "companyName", "Room Co", "address", "12 Main St"));
    }

    private ResultActions send(String path, Map<String, String> input, Cookie... cookies) throws Exception {
        var request = post(path).header(HttpHeaders.ORIGIN, ORIGIN).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input));
        return mvc.perform(cookies.length == 0 ? request : request.cookie(cookies));
    }

    private String state(MvcResult started) throws Exception {
        return UriComponentsBuilder.fromUriString(body(started).get("authorizationUrl").asText()).build()
                .getQueryParams().getFirst("state");
    }

    private static Cookie binding(MvcResult started) {
        String pair = started.getResponse().getHeader(HttpHeaders.SET_COOKIE).split(";", 2)[0];
        return new Cookie(BINDING, pair.substring(pair.indexOf('=') + 1));
    }

    private Map<String, Object> claims(MvcResult result) throws Exception {
        var token = EncryptedJWT.parse(body(result).get("accessToken").asText());
        token.decrypt(new DirectDecrypter(TEST_KEY));
        return token.getJWTClaimsSet().getClaims();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }
}
