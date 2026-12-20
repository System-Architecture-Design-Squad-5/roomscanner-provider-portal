package com.roomscanner.pp.account.login;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Auth Redis caches only a route; account state and credentials still come from PostgreSQL. */
@Component
class LoginRouteCache {

    private static final Duration TTL = Duration.ofMinutes(5);
    private final StringRedisTemplate redis;

    LoginRouteCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    Optional<LoginLocation> find(LocalLoginIdentifier identifier) {
        try {
            return decode(redis.opsForValue().get(key(identifier)));
        } catch (DataAccessException unavailable) {
            // Only the route cache is optional. A miss still requires the authoritative directory.
            return Optional.empty();
        }
    }

    void remember(LocalLoginIdentifier identifier, LoginLocation location) {
        try {
            redis.opsForValue().set(key(identifier), location.providerId() + ":" + location.shardNo(), TTL);
        } catch (DataAccessException unavailable) {
            // The caller already has a directory result; a failed cache write does not invalidate it.
        }
    }

    void forget(LocalLoginIdentifier identifier) {
        try {
            redis.delete(key(identifier));
        } catch (DataAccessException unavailable) {
            // Eviction failure must not turn a route mismatch into a successful credential check.
        }
    }

    private static Optional<LoginLocation> decode(String encoded) {
        if (encoded == null) {
            return Optional.empty();
        }
        String[] parts = encoded.split(":", 2);
        if (parts.length != 2) {
            return Optional.empty();
        }
        try {
            return Optional.of(new LoginLocation(UUID.fromString(parts[0]), Integer.parseInt(parts[1])));
        } catch (IllegalArgumentException malformed) {
            return Optional.empty();
        }
    }

    private static String key(LocalLoginIdentifier identifier) {
        return "shard:" + identifier.directoryKey();
    }
}
