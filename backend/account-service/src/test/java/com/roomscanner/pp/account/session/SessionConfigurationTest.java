package com.roomscanner.pp.account.session;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SessionConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(SessionConfiguration.class);

    @Test
    void issuerIsDisabledByDefaultWithoutAKey() {
        runner.run(context -> assertThat(context).doesNotHaveBean(AccessTokenIssuer.class));
    }

    @Test
    void configuresIssuerWithAValidKeyWhenEnabled() {
        String fixtureKey = Base64.getEncoder().encodeToString(new byte[32]);
        runner.withPropertyValues("pp.sessions.enabled=true", "pp.sessions.encryption-key=" + fixtureKey)
                .run(context -> assertThat(context).hasSingleBean(AccessTokenIssuer.class));
    }

    @ParameterizedTest
    @CsvSource({
            "'', 'JWE_ENCRYPTION_KEY is required when account sessions are enabled'",
            "not-base64!, 'JWE_ENCRYPTION_KEY must be valid Base64'",
            "YWJj, 'JWE_ENCRYPTION_KEY must decode to 32 bytes'"
    })
    void failsStartupWithoutAUsableKeyWhenEnabled(String key, String reason) {
        runner.withPropertyValues("pp.sessions.enabled=true", "pp.sessions.encryption-key=" + key).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseMessage(reason);
        });
    }
}
