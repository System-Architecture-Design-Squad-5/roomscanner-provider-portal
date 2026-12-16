package com.roomscanner.pp.account.activation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class ActivationTokensTest {

    @Test
    void issuesAUrlSafeTokenWithADigestAndExpiry() {
        Instant now = Instant.parse("2026-12-16T09:00:00Z");
        ActivationTokens.Issued token = ActivationTokens.issue(now);

        assertThat(token.value()).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(ActivationTokens.issue(now).value());
        assertThat(Base64.getUrlDecoder().decode(token.value())).hasSize(32);
        assertThat(token.digest()).isEqualTo(ActivationTokens.digest(token.value()));
        assertThat(token.expiresAt()).isEqualTo(now.plus(Duration.ofHours(24)));
        assertThat(token.toString()).doesNotContain(token.value(), token.digest());
    }

    @Test
    void digestsTheEncodedTokenAsLowercaseSha256Hex() {
        assertThat(ActivationTokens.digest("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
