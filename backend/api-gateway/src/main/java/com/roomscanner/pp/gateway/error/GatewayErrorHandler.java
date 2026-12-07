package com.roomscanner.pp.gateway.error;

import com.roomscanner.pp.common.error.CommonErrorCode;
import java.net.ConnectException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Every gateway error in the standard error format. Most important: no running instance of a service, or a
 * service that refuses connections, becomes a controlled {@code 503 SERVICE_UNAVAILABLE}.
 */
@Component
@Order(-2) // before Spring Boot's default handler
public class GatewayErrorHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorHandler.class);

    private final ErrorResponses errors;

    public GatewayErrorHandler(ErrorResponses errors) {
        this.errors = errors;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }
        int status = ex instanceof ResponseStatusException rse ? rse.getStatusCode().value() : 500;
        if (hasCause(ex, ConnectException.class)) {
            status = 503;
        }
        return switch (status) {
            case 503 -> errors.write(exchange, CommonErrorCode.SERVICE_UNAVAILABLE,
                    "This service is temporarily unavailable. Please try again shortly.");
            case 504 -> errors.write(exchange, CommonErrorCode.UPSTREAM_TIMEOUT,
                    "The request took too long. Please try again.");
            case 404 -> errors.write(exchange, CommonErrorCode.RESOURCE_NOT_FOUND, "Resource not found.");
            case 400, 405, 415 -> errors.write(exchange, CommonErrorCode.VALIDATION_ERROR, "Malformed request.");
            default -> {
                log.error("Gateway error on {}", exchange.getRequest().getPath(), ex);
                yield errors.write(exchange, CommonErrorCode.INTERNAL_ERROR,
                        "Something went wrong. Please try again later.");
            }
        };
    }

    private static boolean hasCause(Throwable ex, Class<? extends Throwable> type) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }
}
