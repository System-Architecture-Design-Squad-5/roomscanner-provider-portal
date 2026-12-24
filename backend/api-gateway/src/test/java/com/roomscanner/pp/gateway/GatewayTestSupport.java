package com.roomscanner.pp.gateway;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4JCircuitBreakerFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

/**
 * Real Redis (rate limits, revocation) in Docker, plus a fake backend that plays every service. Services are
 * "discovered" through Spring Cloud's simple discovery client instead of Eureka. pricing-discount-service has
 * no instance on purpose.
 */
@ActiveProfiles("test")
abstract class GatewayTestSupport {

    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
    static final AtomicInteger LOGIN_STATUS = new AtomicInteger(200);
    static final AtomicInteger SSO_STATUS = new AtomicInteger(200);
    static final AtomicInteger LOGIN_CALLS = new AtomicInteger();
    static final DisposableServer BACKEND;

    static {
        REDIS.start();
        BACKEND = HttpServer.create().port(0).route(routes -> routes
                .post("/auth/login", (req, res) -> {
                    LOGIN_CALLS.incrementAndGet();
                    return res.status(LOGIN_STATUS.get()).send();
                })
                .post("/auth/register", (req, res) -> res.status(202).send())
                .post("/auth/sso", (req, res) -> res.status(SSO_STATUS.get()).send())
                .post("/auth/sso/start", (req, res) -> res.status(SSO_STATUS.get()).send())
                .post("/auth/sso/register", (req, res) -> res.status(SSO_STATUS.get()).send())
                .post("/auth/refresh", (req, res) -> res.status(200).send())
                .post("/auth/logout", (req, res) -> res.status(204).send())
                .post("/auth/activate/confirm", (req, res) -> res.status(204).send())
                .post("/auth/activate/resend", (req, res) -> res.status(202).send())
                .get("/**", (req, res) -> res.header("Content-Type", "application/json")
                        // Like the real services: echo the trace ID (the gateway must not send it twice).
                        .header(GatewayHeaders.TRACE_ID, req.requestHeaders().get(GatewayHeaders.TRACE_ID))
                        .sendString(Mono.just(
                        "{\"path\":\"" + req.uri() + "\",\"provider\":\"" + req.requestHeaders().get(GatewayHeaders.PROVIDER_ID)
                                + "\",\"trace\":\"" + req.requestHeaders().get(GatewayHeaders.TRACE_ID) + "\"}"))))
                .bindNow();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String backend = "http://localhost:" + BACKEND.port();
        for (String service : new String[] {"account-service", "catalogue-search-service", "booking-payment-service",
            "pms-subscription-service"}) {
            registry.add("spring.cloud.discovery.client.simple.instances." + service + "[0].uri", () -> backend);
        }
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("pp.gateway.auth.redis.host", REDIS::getHost);
        registry.add("pp.gateway.auth.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    protected WebTestClient client;

    @Autowired
    ReactiveResilience4JCircuitBreakerFactory circuitBreakers;

    @BeforeEach
    void reset() throws Exception {
        REDIS.execInContainer("redis-cli", "FLUSHALL");
        circuitBreakers.getCircuitBreakerRegistry().getAllCircuitBreakers().forEach(cb -> cb.reset());
        LOGIN_STATUS.set(200);
        SSO_STATUS.set(200);
        LOGIN_CALLS.set(0);
    }
}
