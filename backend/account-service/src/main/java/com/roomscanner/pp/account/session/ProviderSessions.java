package com.roomscanner.pp.account.session;

import com.roomscanner.pp.account.session.AccessTokenIssuer.IssuedAccessToken;
import com.roomscanner.pp.account.session.RefreshSessionStore.Snapshot;
import com.roomscanner.pp.account.session.RefreshSessionStore.State;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.ResponseCookie;

/** Session lifecycle after upstream authentication. No credentials are returned before Redis commits. */
public final class ProviderSessions {

    public static final String REFRESH_COOKIE = "__Secure-pp_refresh";

    private final AccessTokenIssuer accessTokens;
    private final RefreshSessionStore store;

    ProviderSessions(AccessTokenIssuer accessTokens, RefreshSessionStore store) {
        this.accessTokens = accessTokens;
        this.store = store;
    }

    public SessionGrant startLocal(UUID providerId) {
        return start(providerId, null);
    }

    /** Call only after Google verification and local onboarding have completed successfully. */
    public SessionGrant startGoogle(UUID providerId, String verifiedGoogleSubject) {
        if (verifiedGoogleSubject == null || verifiedGoogleSubject.isBlank() || verifiedGoogleSubject.length() > 255) {
            throw new IllegalArgumentException("A verified Google subject is required");
        }
        return start(providerId, verifiedGoogleSubject);
    }

    public SessionGrant refresh(String cookie) {
        RefreshCredential current = requireCredential(cookie);
        Snapshot snapshot = requireSession(current);
        UUID providerId = snapshot.state().providerId();
        String googleSubject = snapshot.state().googleSubject();
        RefreshCredential next = RefreshCredential.issue(current.sessionId());
        IssuedAccessToken access = issueAccess(providerId, googleSubject);
        if (!store.rotate(current.sessionId(), snapshot, state(providerId, googleSubject, next, access))) {
            throw invalid();
        }
        return grant(next, access);
    }

    public ResponseCookie logout(String cookie) {
        RefreshCredential credential = requireCredential(cookie);
        if (!store.end(credential.sessionId(), requireSession(credential))) {
            throw invalid();
        }
        return cookie("", Duration.ZERO);
    }

    private SessionGrant start(UUID providerId, String googleSubject) {
        RefreshCredential refresh = RefreshCredential.issue(UUID.randomUUID());
        IssuedAccessToken access = issueAccess(providerId, googleSubject);
        store.create(refresh.sessionId(), state(providerId, googleSubject, refresh, access));
        return grant(refresh, access);
    }

    private IssuedAccessToken issueAccess(UUID providerId, String googleSubject) {
        return googleSubject == null ? accessTokens.issueForProvider(providerId)
                : accessTokens.issueForGoogleProvider(providerId, googleSubject);
    }

    private static State state(UUID providerId, String googleSubject, RefreshCredential refresh, IssuedAccessToken access) {
        return new State(providerId, googleSubject, refresh.digest(), access.tokenId(), access.expiresAt().toEpochMilli());
    }

    private Snapshot requireSession(RefreshCredential credential) {
        return store.find(credential).orElseThrow(ProviderSessions::invalid);
    }

    private static RefreshCredential requireCredential(String value) {
        return RefreshCredential.parse(value).orElseThrow(ProviderSessions::invalid);
    }

    private static ApiException invalid() {
        return new ApiException(CommonErrorCode.UNAUTHORIZED, "Sign in to continue.");
    }

    private static SessionGrant grant(RefreshCredential refresh, IssuedAccessToken access) {
        return new SessionGrant(access.value(), cookie(refresh.value(), RefreshSessionStore.LIFETIME));
    }

    private static ResponseCookie cookie(String value, Duration lifetime) {
        return ResponseCookie.from(REFRESH_COOKIE, value).secure(true).httpOnly(true).sameSite("Lax")
                .path("/auth").maxAge(lifetime).build();
    }

    public record SessionGrant(String accessToken, ResponseCookie refreshCookie) {
        @Override
        public String toString() {
            return "SessionGrant[redacted]";
        }
    }
}
