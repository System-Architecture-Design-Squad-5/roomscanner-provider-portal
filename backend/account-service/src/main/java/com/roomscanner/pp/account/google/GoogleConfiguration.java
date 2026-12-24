package com.roomscanner.pp.account.google;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class GoogleConfiguration {

    /** Without real credentials the service still starts, and Google sign-in answers "not set up". */
    @Bean
    GoogleSignIn googleSignIn(GoogleAuthorizationAttempts attempts, GoogleOnboarding onboarding,
            @Value("${pp.google.client-id:}") String clientId,
            @Value("${pp.google.client-secret:}") String clientSecret,
            @Value("${pp.google.redirect-uri:}") URI redirectUri) {
        GoogleAuthorizationFlow flow = configured(clientId) && configured(clientSecret)
                ? GoogleAuthorizationFlow.forClient(attempts, onboarding, clientId, clientSecret, redirectUri) : null;
        return new GoogleSignIn(flow, onboarding);
    }

    private static boolean configured(String value) {
        return !value.isBlank() && !value.startsWith("change-me");
    }
}
