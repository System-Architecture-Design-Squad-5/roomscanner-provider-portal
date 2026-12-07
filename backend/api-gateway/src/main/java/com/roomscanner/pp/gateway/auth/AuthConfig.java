package com.roomscanner.pp.gateway.auth;

import com.roomscanner.pp.gateway.error.ErrorResponses;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

@Configuration
public class AuthConfig {

    /** Auth Redis lookup when the check is on; a no-op otherwise. Spring closes the connection on shutdown. */
    @Bean
    RevocationChecker revocationChecker(AuthProperties properties) {
        if (!properties.isEnabled()) {
            return tokenId -> Mono.just(false);
        }
        return new RedisRevocationChecker(properties.getRedis());
    }

    @Bean
    JweAuthenticationFilter jweAuthenticationFilter(AuthProperties properties, RevocationChecker revocationChecker,
            ErrorResponses errors) {
        JweTokenVerifier verifier = properties.isEnabled()
                ? new JweTokenVerifier(properties.getEncryptionKey(), Clock.systemUTC())
                : null;
        return new JweAuthenticationFilter(properties, verifier, revocationChecker, errors);
    }
}
