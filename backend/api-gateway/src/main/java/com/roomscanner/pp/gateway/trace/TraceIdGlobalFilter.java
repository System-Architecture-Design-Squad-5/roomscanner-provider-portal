package com.roomscanner.pp.gateway.trace;

import com.roomscanner.pp.common.tracing.TraceContext;
import com.roomscanner.pp.gateway.GatewayHeaders;
import java.util.UUID;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Starts the trace: every routed request reaches the service with a valid {@code X-Trace-Id}. */
@Component
public class TraceIdGlobalFilter implements GlobalFilter, Ordered {

    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        UUID traceId = TraceContext.parse(exchange.getRequest().getHeaders().getFirst(GatewayHeaders.TRACE_ID));
        String value = (traceId != null ? traceId : UUID.randomUUID()).toString();
        exchange.getResponse().getHeaders().set(GatewayHeaders.TRACE_ID, value);
        // The service answers with the same X-Trace-Id and the proxy adds its headers to ours: keep one value.
        exchange.getResponse().beforeCommit(() -> {
            exchange.getResponse().getHeaders().set(GatewayHeaders.TRACE_ID, value);
            return Mono.empty();
        });
        return chain.filter(exchange.mutate()
                .request(r -> r.headers(h -> h.set(GatewayHeaders.TRACE_ID, value)))
                .build());
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
