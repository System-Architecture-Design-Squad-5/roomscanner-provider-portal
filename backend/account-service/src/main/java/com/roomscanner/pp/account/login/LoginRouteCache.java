package com.roomscanner.pp.account.login;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/** Auth Redis caches only a route; account state and credentials still come from PostgreSQL. */
@Component
class LoginRouteCache {

    private static final Duration TTL = Duration.ofMinutes(5);
    private static final RedisScript<Long> FORGET_IF_UNCHANGED = RedisScript.of("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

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
            redis.opsForValue().set(key(identifier), encode(location), TTL);
        } catch (DataAccessException unavailable) {
            // The caller already has a directory result; a failed cache write does not invalidate it.
        }
    }

    void forgetIfUnchanged(LocalLoginIdentifier identifier, LoginLocation stale) {
        try {
            // Preserve a fresh route if another request refilled it after our read.
            redis.execute(FORGET_IF_UNCHANGED, List.of(key(identifier)), encode(stale));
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
            var location = new LoginLocation(UUID.fromString(parts[0]), Integer.parseInt(parts[1]));
            return encode(location).equals(encoded) ? Optional.of(location) : Optional.empty();
        } catch (IllegalArgumentException malformed) {
            return Optional.empty();
        }
    }

    private static String encode(LoginLocation location) {
        return location.providerId() + ":" + location.shardNo();
    }

    private static String key(LocalLoginIdentifier identifier) {
        return "shard:" + identifier.directoryKey();
    }
}
