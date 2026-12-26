package com.roomscanner.pp.gateway.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.ratelimit.AbstractRateLimiter;
import org.springframework.cloud.gateway.support.ConfigurationService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * BE-U04: at most {@code limit} requests in any {@code window} per key (a sliding window, unlike Spring's token
 * bucket, which lets a client exceed the limit while it refills). Rejected requests are not counted.
 *
 * <p>Route config: {@code sliding-window-rate-limiter.limit} and {@code sliding-window-rate-limiter.window}.
 * Over the limit the gateway answers {@code 429} with {@code Retry-After} (seconds). If Cache Redis is down,
 * requests are allowed by default. Routes that opt into fail-closed receive {@code 503} instead.
 */
public class SlidingWindowRateLimiter extends AbstractRateLimiter<SlidingWindowRateLimiter.Config> {

    public static final String CONFIGURATION_PROPERTY_NAME = "sliding-window-rate-limiter";
    public static final String KEY_PREFIX = "request_rate_limiter.";

    private static final Logger log = LoggerFactory.getLogger(SlidingWindowRateLimiter.class);
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final RedisScript<List<Long>> SCRIPT = (RedisScript) RedisScript.of(
            new ClassPathResource("scripts/sliding_window_rate_limiter.lua"), List.class);

    private final ReactiveStringRedisTemplate redis;
    private final Clock clock;

    public SlidingWindowRateLimiter(ReactiveStringRedisTemplate redis, ConfigurationService configurationService,
            Clock clock) {
        super(Config.class, CONFIGURATION_PROPERTY_NAME, configurationService);
        this.redis = redis;
        this.clock = clock;
    }

    @Override
    public Mono<Response> isAllowed(String routeId, String id) {
        Config config = getConfig().get(routeId);
        if (config == null) {
            return Mono.error(new IllegalStateException("No " + CONFIGURATION_PROPERTY_NAME + " config for route "
                    + routeId));
        }
        long now = clock.millis();
        List<String> args = List.of(Long.toString(now), Long.toString(config.getWindow().toMillis()),
                Integer.toString(config.getLimit()), now + "-" + UUID.randomUUID());
        return redis.execute(SCRIPT, List.of(KEY_PREFIX + "{" + id + "}"), args)
                .single()
                .map(result -> {
                    boolean allowed = result.get(0) == 1L;
                    Map<String, String> headers = new LinkedHashMap<>();
                    headers.put("X-RateLimit-Limit", Integer.toString(config.getLimit()));
                    headers.put("X-RateLimit-Remaining", Long.toString(result.get(1)));
                    if (!allowed) {
                        long seconds = Math.max(1, (result.get(2) + 999) / 1000);
                        headers.put("Retry-After", Long.toString(seconds));
                    }
                    return new Response(allowed, headers);
                })
                .onErrorResume(e -> {
                    if (config.isFailClosed()) {
                        log.warn("Rate limiter unavailable, refusing requests on {}", routeId);
                        return Mono.error(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE));
                    }
                    log.warn("Rate limiter unavailable, allowing request: {}", e.getMessage());
                    return Mono.just(new Response(true, Map.of()));
                });
    }

    /** Per-route settings. */
    public static class Config {

        private int limit = 100;

        private Duration window = Duration.ofSeconds(60);
        private boolean failClosed;

        public int getLimit() {
            return limit;
        }

        public Config setLimit(int limit) {
            this.limit = limit;
            return this;
        }

        public Duration getWindow() {
            return window;
        }

        public Config setWindow(Duration window) {
            this.window = window;
            return this;
        }

        public boolean isFailClosed() {
            return failClosed;
        }

        public Config setFailClosed(boolean failClosed) {
            this.failClosed = failClosed;
            return this;
        }
    }
}
