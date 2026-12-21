package com.roomscanner.pp.booking.integration;

import com.roomscanner.pp.booking.config.HoldProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * One Cache Redis key per active hold, {@code hold:{shard}:{quoteId}}, that expires with the hold. Its expiry event
 * tells HoldExpiryWatcher to release the hold straight away. The key is only a signal: the hold itself lives in
 * booking_db, and the sweeper releases it if the key or its event is lost.
 */
@Component
public class HoldExpiryKeys {

    private static final Logger log = LoggerFactory.getLogger(HoldExpiryKeys.class);
    private static final String PREFIX = "hold:";
    private static final Duration EXPIRY_MARGIN = Duration.ofSeconds(1);

    private final StringRedisTemplate redis;
    private final Clock clock;
    private final boolean enabled;

    public HoldExpiryKeys(StringRedisTemplate redis, Clock clock, HoldProperties properties) {
        this.redis = redis;
        this.clock = clock;
        this.enabled = properties.redisExpiry();
    }

    /** Sets the key to expire at {@code expiresAt}. A Redis failure is logged, not thrown: the sweeper covers it. */
    public void schedule(String shard, UUID quoteId, Instant expiresAt) {
        if (!enabled) {
            return;
        }
        Duration ttl = Duration.between(clock.instant(), expiresAt);
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }
        try {
            // One extra second, so the key never expires before the hold does if Redis's clock is slightly ahead.
            redis.opsForValue().set(key(shard, quoteId), "1", ttl.plus(EXPIRY_MARGIN));
        } catch (RuntimeException e) {
            log.warn("Could not set the Redis expiry key for quote {}; the sweeper will release its hold", quoteId, e);
        }
    }

    public static String key(String shard, UUID quoteId) {
        return PREFIX + shard + ":" + quoteId;
    }

    /** The shard and quote ID in a {@code hold:} key, or empty for any other key. */
    public static Optional<HoldKey> parse(String key) {
        if (key == null || !key.startsWith(PREFIX)) {
            return Optional.empty();
        }
        String[] parts = key.substring(PREFIX.length()).split(":", 2);
        if (parts.length != 2) {
            return Optional.empty();
        }
        try {
            return Optional.of(new HoldKey(parts[0], UUID.fromString(parts[1])));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public record HoldKey(String shard, UUID quoteId) {
    }
}
