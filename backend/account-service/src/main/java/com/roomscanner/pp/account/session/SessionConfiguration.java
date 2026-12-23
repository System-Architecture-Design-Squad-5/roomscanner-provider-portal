package com.roomscanner.pp.account.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "pp.sessions", name = "enabled", havingValue = "true")
class SessionConfiguration {

    @Bean
    AccessTokenIssuer accessTokenIssuer(@Value("${pp.sessions.encryption-key:}") String encryptionKey) {
        return new AccessTokenIssuer(encryptionKey, Clock.systemUTC());
    }

    @Bean
    ProviderSessions providerSessions(AccessTokenIssuer accessTokens, StringRedisTemplate redis, ObjectMapper json) {
        return new ProviderSessions(accessTokens, new RefreshSessionStore(redis, json));
    }
}
