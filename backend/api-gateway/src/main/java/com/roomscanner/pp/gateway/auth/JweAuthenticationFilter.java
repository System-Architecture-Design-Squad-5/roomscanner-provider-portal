package com.roomscanner.pp.gateway.auth;

import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.gateway.GatewayHeaders;
import com.roomscanner.pp.gateway.error.ErrorResponses;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import reactor.core.publisher.Mono;

/**
 * Runs before routing (and before the rate limiter, which keys on the provider):
 *
 * <ol>
 *   <li>removes any client-sent {@code X-Provider-Id};</li>
 *   <li>public paths and CORS preflights pass without a token;</li>
 *   <li>otherwise requires {@code Authorization: Bearer <JWE>}, checks it and its revocation, and forwards
 *       {@code X-Provider-Id}. Invalid or revoked tokens get 401; unavailable revocation state gets 503.</li>
 * </ol>
 *
 * With {@code pp.gateway.auth.enabled=false} only step 1 runs.
 */
public class JweAuthenticationFilter implements GlobalFilter, Ordered {

    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    private static final Logger log = LoggerFactory.getLogger(JweAuthenticationFilter.class);
    private static final String BEARER = "Bearer ";

    private final boolean enabled;
    private final List<PathPattern> publicPaths;
    private final JweTokenVerifier verifier;
    private final RevocationChecker revocation;
    private final ErrorResponses errors;

    public JweAuthenticationFilter(AuthProperties properties, JweTokenVerifier verifier, RevocationChecker revocation,
            ErrorResponses errors) {
        this.enabled = properties.isEnabled();
        this.publicPaths = properties.getPublicPaths().stream().map(PathPatternParser.defaultInstance::parse).toList();
        this.verifier = verifier;
        this.revocation = revocation;
        this.errors = errors;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerWebExchange stripped = exchange.mutate()
                .request(r -> r.headers(h -> h.remove(GatewayHeaders.PROVIDER_ID)))
                .build();
        if (!enabled || isPublic(stripped) || HttpMethod.OPTIONS.equals(stripped.getRequest().getMethod())) {
            return chain.filter(stripped);
        }

        String header = stripped.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER)) {
            return unauthorized(stripped, "Sign in to continue.");
        }
        AccessToken token;
        try {
            token = verifier.verify(header.substring(BEARER.length()).trim());
        } catch (InvalidTokenException e) {
            log.debug("Rejected token: {}", e.getMessage());
            return unauthorized(stripped, "Your session has expired. Please sign in again.");
        }
        return revocation.isRevoked(token.tokenId())
                .switchIfEmpty(Mono.error(new IllegalStateException("Missing revocation result")))
                .onErrorResume(failed -> errors.write(stripped, CommonErrorCode.SERVICE_UNAVAILABLE,
                        "Session verification is temporarily unavailable.").then(Mono.empty()))
                .flatMap(revoked -> {
                    if (revoked) {
                        return unauthorized(stripped, "Your session has ended. Please sign in again.");
                    }
                    return chain.filter(stripped.mutate()
                            .request(r -> r.headers(h -> h.set(GatewayHeaders.PROVIDER_ID, token.providerId())))
                            .build());
                });
    }

    private boolean isPublic(ServerWebExchange exchange) {
        PathContainer path = exchange.getRequest().getPath().pathWithinApplication();
        return publicPaths.stream().anyMatch(p -> p.matches(path));
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        return errors.write(exchange, CommonErrorCode.UNAUTHORIZED, message);
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
