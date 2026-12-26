package com.roomscanner.pp.gateway.ratelimit;

import com.roomscanner.pp.gateway.GatewayHeaders;
import java.net.InetSocketAddress;
import java.time.Clock;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.support.ConfigurationService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * BE-U04 rate limits on Cache Redis ({@code request_rate_limiter.{key}}):
 *
 * <ul>
 *   <li>{@code providerKeyResolver}: 100 requests per 60 s per provider, across all routes; per client IP before
 *       sign-in or while the token check is off.</li>
 *   <li>{@code loginIpKeyResolver}: 20 requests per 60 s per client IP on login and register.</li>
 *   <li>{@code activationIpKeyResolver}: 10 requests per 60 s per client IP on confirmation and resend.</li>
 * </ul>
 */
@Configuration
public class KeyResolverConfig {

    @Bean
    @Primary
    SlidingWindowRateLimiter slidingWindowRateLimiter(ReactiveStringRedisTemplate redis,
            ConfigurationService configurationService) {
        return new SlidingWindowRateLimiter(redis, configurationService, Clock.systemUTC());
    }

    @Bean
    @Primary
    KeyResolver providerKeyResolver() {
        return exchange -> {
            String provider = exchange.getRequest().getHeaders().getFirst(GatewayHeaders.PROVIDER_ID);
            return Mono.just(provider != null ? "provider:" + provider : "ip:" + clientIp(exchange));
        };
    }

    @Bean
    KeyResolver loginIpKeyResolver() {
        return exchange -> Mono.just("login-ip:" + clientIp(exchange));
    }

    @Bean
    KeyResolver activationIpKeyResolver() {
        return exchange -> Mono.just("activation-ip:" + clientIp(exchange));
    }

    @Bean
    KeyResolver passwordResetRequestIpKeyResolver() {
        return exchange -> Mono.just("reset-request-ip:" + clientIp(exchange));
    }

    @Bean
    KeyResolver passwordResetConfirmIpKeyResolver() {
        return exchange -> Mono.just("reset-confirm-ip:" + clientIp(exchange));
    }

    static String clientIp(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        if (remote == null) {
            return "unknown";
        }
        return remote.getAddress() != null ? remote.getAddress().getHostAddress() : remote.getHostString();
    }
}
