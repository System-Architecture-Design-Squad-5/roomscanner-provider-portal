package com.roomscanner.pp.event.web;

import com.roomscanner.pp.common.tracing.TraceContext;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Setup check only: proves the service runs and registers in Eureka (no gateway route: it only talks over Kafka). Remove when the service has real endpoints.
 */
@RestController
class PingController {

    private final Environment environment;

    PingController(Environment environment) {
        this.environment = environment;
    }

    @GetMapping("/events/ping")
    Map<String, Object> ping(@RequestHeader(value = "X-Provider-Id", required = false) String providerId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", environment.getProperty("spring.application.name"));
        body.put("port", environment.getProperty("local.server.port"));
        body.put("providerId", providerId);
        UUID traceId = TraceContext.current();
        body.put("traceId", traceId == null ? null : traceId.toString());
        body.put("time", Instant.now().toString());
        return body;
    }
}
