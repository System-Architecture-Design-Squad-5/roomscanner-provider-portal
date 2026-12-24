package com.roomscanner.pp.account.google;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Google sign-in and sign-up as the web layer sees it (PP-REG-U01, U02, PP-LOGIN-U01). A {@link Verified} result is
 * the only one that authorizes a session; this class doesn't issue it.
 */
public final class GoogleSignIn {

    /** How long the browser has to come back from Google. */
    public static final Duration ATTEMPT_LIFETIME = GoogleAuthorizationAttempts.LIFETIME;

    private final GoogleAuthorizationFlow flow;
    private final GoogleOnboarding onboarding;

    /** @param flow null when no Google credentials are configured */
    GoogleSignIn(GoogleAuthorizationFlow flow, GoogleOnboarding onboarding) {
        this.flow = flow;
        this.onboarding = onboarding;
    }

    public Started start() {
        var start = requireFlow().begin();
        return new Started(start.authorizationUrl(), start.browserBinding());
    }

    /** Exchanges the callback's code. A new Google account still has to supply its missing profile fields. */
    public Outcome exchange(String code, String state, String browserBinding) {
        return switch (requireFlow().complete(code, state, browserBinding)) {
            case GoogleOnboarding.Account account -> verified(account);
            case GoogleOnboarding.Pending pending ->
                    new SignUpRequired(pending.signUpToken(), pending.email(), pending.missingFields());
        };
    }

    /** Creates the account for a verified Google identity. It never gets a local password. */
    public Verified completeSignUp(String signUpToken, String phone, String countryOfResidence, String companyName,
            String address) {
        requireFlow();
        return verified(onboarding.complete(signUpToken, phone, countryOfResidence, companyName, address));
    }

    private GoogleAuthorizationFlow requireFlow() {
        if (flow == null) {
            throw new ApiException(CommonErrorCode.BUSINESS_RULE_VIOLATION,
                    "Google sign-in is not set up in this environment.");
        }
        return flow;
    }

    private static Verified verified(GoogleOnboarding.Account account) {
        return new Verified(account.providerId(), account.googleSubject());
    }

    /** @param browserBinding secret for the browser's HttpOnly cookie; never put it in a URL or response body */
    public record Started(URI authorizationUrl, String browserBinding) {
        @Override
        public String toString() {
            return "GoogleSignInStarted[redacted]";
        }
    }

    public sealed interface Outcome permits Verified, SignUpRequired { }

    public record Verified(UUID providerId, String googleSubject) implements Outcome { }

    public record SignUpRequired(String signUpToken, String email, List<String> missingFields) implements Outcome {
        @Override
        public String toString() {
            return "GoogleSignUpRequired[redacted]";
        }
    }
}
