package com.roomscanner.pp.gateway.error;

import com.roomscanner.pp.common.error.CommonErrorCode;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Circuit-breaker fallback (login route): a controlled 503, kept distinct from 401 wrong credentials. */
@RestController
public class FallbackController {

    private final ErrorResponses errors;

    public FallbackController(ErrorResponses errors) {
        this.errors = errors;
    }

    @RequestMapping("/fallback/unavailable")
    public Mono<Void> unavailable(ServerWebExchange exchange) {
        return errors.write(exchange, CommonErrorCode.SERVICE_UNAVAILABLE,
                "Sign-in is temporarily unavailable. Please try again in a moment.");
    }
}
