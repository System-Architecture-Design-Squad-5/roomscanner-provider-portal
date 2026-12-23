package com.roomscanner.pp.account.web;

import com.roomscanner.pp.account.google.GoogleSignIn;
import com.roomscanner.pp.account.session.ProviderSessions;
import com.roomscanner.pp.account.session.SessionHttp;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Google sign-in for the browser: start, then exchange the callback's code, then for a new account register the
 * missing fields. Both ways in end with the same application session as a local sign-in (PP-LOGIN-U01, U02).
 */
@RestController
@RequestMapping("/auth/sso")
@ConditionalOnProperty(prefix = "pp.sessions", name = "enabled", havingValue = "true")
public class GoogleSsoController {

    /** Ties the callback to the browser that started, so nobody can be signed in with someone else's code. */
    static final String BINDING_COOKIE = "__Secure-pp_google";

    private final GoogleSignIn google;
    private final ProviderSessions sessions;
    private final SessionHttp http;

    GoogleSsoController(GoogleSignIn google, ProviderSessions sessions, SessionHttp http) {
        this.google = google;
        this.sessions = sessions;
        this.http = http;
    }

    @PostMapping("/start")
    ResponseEntity<StartResponse> start(@RequestHeader HttpHeaders headers) {
        http.requireOrigin(headers);
        var started = google.start();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE,
                        bindingCookie(started.browserBinding(), GoogleSignIn.ATTEMPT_LIFETIME).toString())
                .body(new StartResponse(started.authorizationUrl()));
    }

    /** Answers with an access token for a known account, or with what a new account still has to supply. */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> exchange(@RequestHeader HttpHeaders headers, HttpServletRequest request,
            @RequestBody Callback input) {
        http.requireOrigin(headers);
        var outcome = google.exchange(input.code(), input.state(), SessionHttp.singleCookie(request, BINDING_COOKIE));
        ResponseEntity<?> answer = switch (outcome) {
            case GoogleSignIn.Verified account -> signedIn(account);
            case GoogleSignIn.SignUpRequired signUp ->
                    ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(signUp);
        };
        var answerHeaders = new HttpHeaders(); // the answer's own headers are read-only
        answerHeaders.addAll(answer.getHeaders());
        answerHeaders.add(HttpHeaders.SET_COOKIE, bindingCookie("", Duration.ZERO).toString());
        return new ResponseEntity<>(answer.getBody(), answerHeaders, answer.getStatusCode());
    }

    @PostMapping(path = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<SessionHttp.AccessResponse> register(@RequestHeader HttpHeaders headers, @RequestBody SignUp input) {
        http.requireOrigin(headers);
        return signedIn(google.completeSignUp(input.signUpToken(), input.phone(), input.countryOfResidence(),
                input.companyName(), input.address()));
    }

    private ResponseEntity<SessionHttp.AccessResponse> signedIn(GoogleSignIn.Verified account) {
        return http.granted(sessions.startGoogle(account.providerId(), account.googleSubject()));
    }

    private static ResponseCookie bindingCookie(String value, Duration lifetime) {
        return ResponseCookie.from(BINDING_COOKIE, value).secure(true).httpOnly(true).sameSite("Lax")
                .path("/auth/sso").maxAge(lifetime).build();
    }

    record StartResponse(URI authorizationUrl) { }

    record Callback(String code, String state) {
        @Override
        public String toString() {
            return "GoogleCallback[redacted]";
        }
    }

    record SignUp(String signUpToken, String phone, String countryOfResidence, String companyName, String address) {
        @Override
        public String toString() {
            return "GoogleSignUp[redacted]";
        }
    }
}
