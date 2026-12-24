package com.roomscanner.pp.account.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.roomscanner.pp.account.google.GoogleIdentityVerifier.VerifiedIdentity;
import com.roomscanner.pp.common.error.ApiException;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

class GoogleAuthorizationFlowTest {

    private static final URI CALLBACK = URI.create("https://provider.example.test/sso/callback");
    private final GoogleAuthorizationAttempts attempts = mock(GoogleAuthorizationAttempts.class);
    private final GoogleOnboarding onboarding = mock(GoogleOnboarding.class);
    private final GoogleIdentityVerifier verifier = mock(GoogleIdentityVerifier.class);
    private final RestClient.Builder rest = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
    private final GoogleAuthorizationFlow flow = new GoogleAuthorizationFlow(attempts, onboarding, verifier,
            rest.build(), "client-id", "test-secret", CALLBACK);

    @Test
    void startsWithServerStateNonceAndPkceWithoutPuttingTheBrowserBindingInTheRedirect() {
        when(attempts.create()).thenReturn(new GoogleAuthorizationAttempts.Start("state", "binding", "nonce", "challenge"));
        var start = flow.begin();
        var location = UriComponentsBuilder.fromUri(start.authorizationUrl()).build();
        assertThat(location.getHost()).isEqualTo("accounts.google.com");
        assertThat(location.getQueryParams()).containsEntry("state", List.of("state"))
                .containsEntry("nonce", List.of("nonce")).containsEntry("code_challenge", List.of("challenge"))
                .containsEntry("code_challenge_method", List.of("S256"));
        assertThat(start.authorizationUrl().toString()).doesNotContain("binding", "test-secret");
        assertThat(start.toString()).doesNotContain("binding", "state", "nonce");
    }

    @Test
    void exchangesOnlyAConsumedAttemptWithTheConfiguredCallbackAndItsOwnVerifier() {
        when(attempts.take("state", "binding")).thenReturn(Optional.of(new GoogleAuthorizationAttempts.Consumed("nonce", "verifier")));
        var identity = new VerifiedIdentity("subject", "provider@example.test");
        when(verifier.verify("id-token", "nonce")).thenReturn(Optional.of(identity));
        var pending = new GoogleOnboarding.Pending("signup-ticket", "provider@example.test", List.of("phone"));
        when(onboarding.begin(identity)).thenReturn(pending);
        var expected = new LinkedMultiValueMap<String, String>();
        expected.set("grant_type", "authorization_code");
        expected.set("code", "callback-code");
        expected.set("redirect_uri", CALLBACK.toString());
        expected.set("client_id", "client-id");
        expected.set("client_secret", "test-secret");
        expected.set("code_verifier", "verifier");
        server.expect(requestTo("https://oauth2.googleapis.com/token")).andExpect(method(HttpMethod.POST))
                .andExpect(content().formData(expected)).andRespond(withSuccess("{\"id_token\":\"id-token\"}", MediaType.APPLICATION_JSON));
        assertThat(flow.complete("callback-code", "state", "binding")).isEqualTo(pending);
        server.verify();
    }

    @Test
    void missingOrMismatchedAttemptDoesNotSendTheCodeAnywhere() {
        when(attempts.take("state", "different-browser")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> flow.complete("callback-code", "state", "different-browser"))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(verifier, onboarding);
        server.verify();
    }
}
