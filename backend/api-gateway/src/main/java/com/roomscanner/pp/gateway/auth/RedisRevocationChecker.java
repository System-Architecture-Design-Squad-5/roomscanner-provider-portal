package com.roomscanner.pp.gateway.auth;

import java.time.Duration;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import reactor.core.publisher.Mono;

/**
 * Looks up {@code revoked:{jti}} on <b>Auth Redis</b> (read-only ACL user {@code api-gateway}).
 *
 * <p>Owns its own connection instead of a second {@code RedisConnectionFactory} bean, so Spring Boot's default
 * connection stays on Cache Redis, where the rate limiter needs it.
 */
public class RedisRevocationChecker implements RevocationChecker, DisposableBean {

    public static final String PREFIX = "revoked:";

    private final LettuceConnectionFactory connectionFactory;
    private final ReactiveStringRedisTemplate redis;

    public RedisRevocationChecker(AuthProperties.Redis config) {
        RedisStandaloneConfiguration standalone = new RedisStandaloneConfiguration(config.getHost(), config.getPort());
        if (config.getUsername() != null && !config.getUsername().isBlank()) {
            standalone.setUsername(config.getUsername());
        }
        if (config.getPassword() != null && !config.getPassword().isBlank()) {
            standalone.setPassword(config.getPassword());
        }
        this.connectionFactory = new LettuceConnectionFactory(standalone);
        this.connectionFactory.afterPropertiesSet();
        this.connectionFactory.start();
        this.redis = new ReactiveStringRedisTemplate(connectionFactory);
    }

    @Override
    public Mono<Boolean> isRevoked(String tokenId) {
        return redis.hasKey(PREFIX + tokenId).timeout(Duration.ofSeconds(1));
    }

    @Override
    public void destroy() {
        connectionFactory.destroy();
    }
}
