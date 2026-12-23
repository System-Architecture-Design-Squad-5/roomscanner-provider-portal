package com.roomscanner.pp.account.web;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.roomscanner.pp.account.identity.PasswordHashes;
import com.roomscanner.pp.account.login.LocalAuthentication;
import com.roomscanner.pp.account.session.ProviderSessions;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@ConditionalOnProperty(prefix = "pp.sessions", name = "enabled", havingValue = "true")
class SessionController {

    private static final int MAX_LOGIN_BODY_BYTES = 16 * 1024;
    private static final int MAX_IDENTIFIER_LENGTH = 254;
    private final LocalAuthentication local;
    private final ProviderSessions sessions;
    private final ObjectReader loginJson;
    private final Set<String> allowedOrigins;

    SessionController(LocalAuthentication local, ProviderSessions sessions, ObjectMapper json,
            @Value("${pp.sessions.allowed-origins}") String configuredOrigins) {
        this.local = local;
        this.sessions = sessions;
        this.loginJson = json.readerFor(JsonNode.class).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
        this.allowedOrigins = Arrays.stream(configuredOrigins.split(",")).map(String::strip)
                .filter(origin -> origin.startsWith("https://") || origin.startsWith("http://"))
                .collect(Collectors.toUnmodifiableSet());
        if (allowedOrigins.isEmpty()) {
            throw new IllegalStateException("Account sessions require an allowed frontend origin");
        }
    }

    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<AccessResponse> login(@RequestHeader HttpHeaders headers, HttpServletRequest request) {
        requireOrigin(headers);
        LoginInput login = readLogin(request);
        if (!(local.authenticate(login.identifier(), login.password()) instanceof LocalAuthentication.Principal principal)) {
            // An anonymous response must not disclose that an identifier belongs to a locked provider.
            throw new ApiException(CommonErrorCode.UNAUTHORIZED, "Invalid sign-in credentials.");
        }
        return response(sessions.startLocal(principal.providerId()));
    }

    @PostMapping("/refresh")
    ResponseEntity<AccessResponse> refresh(@RequestHeader HttpHeaders headers, HttpServletRequest request) {
        requireOrigin(headers);
        return response(sessions.refresh(refreshCookie(request)));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@RequestHeader HttpHeaders headers, HttpServletRequest request) {
        requireOrigin(headers);
        var expiredCookie = sessions.logout(refreshCookie(request));
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, expiredCookie.toString()).build();
    }

    private void requireOrigin(HttpHeaders headers) {
        List<String> origins = headers.getOrEmpty(HttpHeaders.ORIGIN);
        if (origins.size() != 1 || !allowedOrigins.contains(origins.getFirst())) {
            throw new ApiException(CommonErrorCode.FORBIDDEN, "Session request origin is not allowed.");
        }
    }

    private LoginInput readLogin(HttpServletRequest request) {
        if (request.getContentLengthLong() > MAX_LOGIN_BODY_BYTES) {
            throw tooLarge();
        }
        try {
            byte[] body = request.getInputStream().readNBytes(MAX_LOGIN_BODY_BYTES + 1);
            if (body.length > MAX_LOGIN_BODY_BYTES) {
                throw tooLarge();
            }
            JsonNode json = loginJson.readValue(body);
            if (json == null || !json.isObject() || json.size() != 2) {
                throw malformed();
            }
            String identifier = text(json.get("identifier"), MAX_IDENTIFIER_LENGTH);
            String password = text(json.get("password"), PasswordHashes.MAX_PASSWORD_LENGTH);
            return new LoginInput(identifier, password);
        } catch (IOException failed) {
            throw malformed();
        }
    }

    private static String text(JsonNode value, int maxLength) {
        if (value == null || !value.isTextual()) {
            throw malformed();
        }
        String text = value.textValue();
        if (text.isEmpty() || text.length() > maxLength) {
            throw malformed();
        }
        return text;
    }

    private static ApiException malformed() {
        return new ApiException(CommonErrorCode.VALIDATION_ERROR, "Malformed sign-in request.");
    }

    private static ApiException tooLarge() {
        return new ApiException(CommonErrorCode.PAYLOAD_TOO_LARGE, "Request body exceeds 16 KiB.");
    }

    private static String refreshCookie(HttpServletRequest request) {
        String found = null;
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (ProviderSessions.REFRESH_COOKIE.equals(cookie.getName())) {
                    if (found != null) {
                        return null; // Ambiguous cookie order must not select a session.
                    }
                    found = cookie.getValue();
                }
            }
        }
        return found;
    }

    private static ResponseEntity<AccessResponse> response(ProviderSessions.SessionGrant grant) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, grant.refreshCookie().toString())
                .body(new AccessResponse(grant.accessToken()));
    }

    private record LoginInput(String identifier, String password) {
        @Override
        public String toString() {
            return "LoginInput[redacted]";
        }
    }

    record AccessResponse(String accessToken) {
        @Override
        public String toString() {
            return "AccessResponse[redacted]";
        }
    }
}
