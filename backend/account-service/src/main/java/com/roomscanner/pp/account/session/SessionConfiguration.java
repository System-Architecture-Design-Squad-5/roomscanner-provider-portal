package com.roomscanner.pp.account.session;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "pp.sessions", name = "enabled", havingValue = "true")
class SessionConfiguration {

    @Bean
    AccessTokenIssuer accessTokenIssuer(@Value("${pp.sessions.encryption-key:}") String encryptionKey) {
        return new AccessTokenIssuer(encryptionKey, Clock.systemUTC());
    }
}
