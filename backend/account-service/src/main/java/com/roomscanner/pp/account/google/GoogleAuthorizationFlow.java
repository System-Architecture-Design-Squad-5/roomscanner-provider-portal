package com.roomscanner.pp.account.google;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/** Internal authorization-code coordinator. The HTTP adapter must bind attempts to a secure browser cookie. */
final class GoogleAuthorizationFlow {

    private static final String AUTHORIZE = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN = "https://oauth2.googleapis.com/token";
    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "[::1]");
    private static final ParameterizedTypeReference<Map<String, Object>> TOKEN_BODY = new ParameterizedTypeReference<>() { };

    private final GoogleAuthorizationAttempts attempts;
    private final GoogleOnboarding onboarding;
    private final GoogleIdentityVerifier verifier;
    private final RestClient rest;
    private final String clientId;
    private final String clientSecret;
    private final URI redirectUri;

    static GoogleAuthorizationFlow forClient(GoogleAuthorizationAttempts attempts, GoogleOnboarding onboarding,
            String clientId, String clientSecret, URI redirectUri) {
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var requests = new JdkClientHttpRequestFactory(client);
        requests.setReadTimeout(Duration.ofSeconds(5));
        return new GoogleAuthorizationFlow(attempts, onboarding, GoogleIdentityVerifier.forClient(clientId),
                RestClient.builder().requestFactory(requests).build(), clientId, clientSecret, redirectUri);
    }

    GoogleAuthorizationFlow(GoogleAuthorizationAttempts attempts, GoogleOnboarding onboarding,
            GoogleIdentityVerifier verifier, RestClient rest, String clientId, String clientSecret, URI redirectUri) {
        if (clientId == null || clientId.isBlank() || clientSecret == null || clientSecret.isBlank()) {
            throw new IllegalArgumentException("Google OAuth credentials are required");
        }
        if (redirectUri == null || redirectUri.getHost() == null || redirectUri.getRawUserInfo() != null
                || redirectUri.getRawQuery() != null || redirectUri.getRawFragment() != null
                || !"/sso/callback".equals(redirectUri.getRawPath())
                || (!"https".equals(redirectUri.getScheme())
                    && !("http".equals(redirectUri.getScheme()) && LOOPBACK.contains(redirectUri.getHost())))) {
            throw new IllegalArgumentException("Configure the exact HTTPS Google callback URI (HTTP on loopback only)");
        }
        this.attempts = attempts;
        this.onboarding = onboarding;
        this.verifier = verifier;
        this.rest = rest;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
    }

    Start begin() {
        var attempt = attempts.create();
        URI url = UriComponentsBuilder.fromUriString(AUTHORIZE)
                .queryParam("client_id", clientId).queryParam("redirect_uri", redirectUri)
                .queryParam("response_type", "code").queryParam("scope", "openid email")
                .queryParam("state", attempt.state()).queryParam("nonce", attempt.nonce())
                .queryParam("code_challenge", attempt.codeChallenge()).queryParam("code_challenge_method", "S256")
                .build().encode().toUri();
        return new Start(url, attempt.browserBinding());
    }

    GoogleOnboarding.Result complete(String code, String state, String browserBinding) {
        if (code == null || code.isBlank() || code.length() > 2048 || code.codePoints().anyMatch(Character::isISOControl)) {
            throw invalid();
        }
        var attempt = attempts.take(state, browserBinding).orElseThrow(GoogleAuthorizationFlow::invalid);
        String token = exchange(code, attempt.pkceVerifier());
        try {
            return onboarding.begin(verifier.verify(token, attempt.nonce()).orElseThrow(GoogleAuthorizationFlow::invalid));
        } catch (JwtException unavailable) {
            throw unavailable();
        }
    }

    private String exchange(String code, String verifier) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri.toString());
        form.add("code_verifier", verifier);
        try {
            var response = rest.post().uri(TOKEN).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(TOKEN_BODY);
            if (response == null || !(response.get("id_token") instanceof String token) || token.isBlank()) {
                throw invalid();
            }
            return token;
        } catch (RestClientResponseException response) {
            if (response.getStatusCode().value() == 400) {
                throw invalid();
            }
            throw unavailable();
        } catch (RestClientException failure) {
            throw unavailable();
        }
    }

    private static ApiException invalid() {
        return new ApiException(CommonErrorCode.UNAUTHORIZED, "Google sign-in did not complete. Start again.");
    }

    private static ApiException unavailable() {
        return new ApiException(CommonErrorCode.SERVICE_UNAVAILABLE, "Google sign-in is temporarily unavailable.");
    }

    record Start(URI authorizationUrl, String browserBinding) {
        @Override public String toString() { return "GoogleAuthorizationRedirect[redacted]"; }
    }
}
