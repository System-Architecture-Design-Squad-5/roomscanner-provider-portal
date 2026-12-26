package com.roomscanner.pp.booking.config;

import com.roomscanner.pp.booking.application.HoldExpiryWatcher;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Listens for Cache Redis key-expiry events (the server runs with {@code notify-keyspace-events Ex}, see
 * infra/README.md) and passes expired {@code hold:} keys to {@link HoldExpiryWatcher}. Every booking instance gets
 * every event; releasing a hold is safe to repeat.
 */
@Configuration
@ConditionalOnProperty(prefix = "pp.booking.holds", name = "redis-expiry", havingValue = "true", matchIfMissing = true)
public class RedisHoldExpiryConfig {

    static final PatternTopic EXPIRED_KEYS = new PatternTopic("__keyevent@*__:expired");

    @Bean
    public RedisMessageListenerContainer holdExpiryListener(RedisConnectionFactory redis, HoldExpiryWatcher watcher) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(redis);
        container.addMessageListener(
                (message, pattern) -> watcher.onExpiredKey(new String(message.getBody(), StandardCharsets.UTF_8)),
                EXPIRED_KEYS);
        return container;
    }
}
