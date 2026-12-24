package com.roomscanner.pp.account.session;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** The HTTP rules every endpoint that starts or changes a session shares: local sign-in and Google sign-in. */
@Component
@ConditionalOnProperty(prefix = "pp.sessions", name = "enabled", havingValue = "true")
public class SessionHttp {

    private final Set<String> allowedOrigins;

    SessionHttp(@Value("${pp.sessions.allowed-origins}") String configuredOrigins) {
        this.allowedOrigins = Arrays.stream(configuredOrigins.split(",")).map(String::strip)
                .filter(origin -> origin.startsWith("https://") || origin.startsWith("http://"))
                .collect(Collectors.toUnmodifiableSet());
        if (allowedOrigins.isEmpty()) {
            throw new IllegalStateException("Account sessions require an allowed frontend origin");
        }
    }

    public void requireOrigin(HttpHeaders headers) {
        List<String> origins = headers.getOrEmpty(HttpHeaders.ORIGIN);
        if (origins.size() != 1 || !allowedOrigins.contains(origins.getFirst())) {
            throw new ApiException(CommonErrorCode.FORBIDDEN, "Session request origin is not allowed.");
        }
    }

    /** The access token in the body, the refresh credential only in its HttpOnly cookie. */
    public ResponseEntity<AccessResponse> granted(ProviderSessions.SessionGrant grant) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, grant.refreshCookie().toString())
                .body(new AccessResponse(grant.accessToken()));
    }

    /** The cookie's value, or null when it is absent or sent more than once: cookie order must not pick a session. */
    public static String singleCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        List<Cookie> found = Arrays.stream(cookies).filter(cookie -> name.equals(cookie.getName())).toList();
        return found.size() == 1 ? found.getFirst().getValue() : null;
    }

    public record AccessResponse(String accessToken) {
        @Override
        public String toString() {
            return "AccessResponse[redacted]";
        }
    }
}
