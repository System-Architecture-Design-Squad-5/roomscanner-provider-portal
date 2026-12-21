package com.roomscanner.pp.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutingIT extends GatewayTestSupport {

    @BeforeEach
    void allowTimeForTheGatewayFallback() {
        // Keep the real HTTP client, with more time than the gateway's five-second time limiter.
        client = client.mutate().responseTimeout(Duration.ofSeconds(12)).build();
    }

    @Test
    void routesThroughDiscoveryWithTraceIdAndWithoutClientProviderId() {
        client.get().uri("/accounts/ping")
                .header(GatewayHeaders.PROVIDER_ID, "spoofed-provider")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().exists(GatewayHeaders.TRACE_ID)
                .expectBody()
                .jsonPath("$.path").isEqualTo("/accounts/ping")
                .jsonPath("$.provider").isEqualTo("null")
                .jsonPath("$.trace").value(t -> assertThat(UUID.fromString((String) t)).isNotNull());
    }

    @Test
    void keepsAValidClientTraceId() {
        String trace = UUID.randomUUID().toString();
        client.get().uri("/bookings/ping").header(GatewayHeaders.TRACE_ID, trace).exchange()
                .expectStatus().isOk()
                .expectHeader().valuesMatch(GatewayHeaders.TRACE_ID, trace) // exactly one value
                .expectBody().jsonPath("$.trace").isEqualTo(trace);
    }

    @Test
    void corsLetsTheFrontendReadTraceIdAndRetryAfter() {
        client.get().uri("/accounts/ping").header("Origin", "http://localhost:5173").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "http://localhost:5173")
                .expectHeader().value("Access-Control-Expose-Headers",
                        exposed -> assertThat(exposed).contains("X-Trace-Id", "Retry-After"));
    }

    @Test
    void the101stRequestInAMinuteIsRejectedAcrossAllRoutes() {
        String[] paths = {"/branches/ping", "/bookings/ping", "/pms/ping", "/accounts/ping"};
        for (int i = 0; i < 100; i++) {
            client.get().uri(paths[i % paths.length]).exchange()
                    .expectStatus().isOk()
                    .expectHeader().valueEquals("X-RateLimit-Remaining", String.valueOf(99 - i));
        }
        client.get().uri("/rooms/ping").exchange()
                .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
                .expectHeader().value("Retry-After", v -> assertThat(Integer.parseInt(v)).isBetween(1, 60));
    }

    @Test
    void loginIsLimitedTo20PerMinutePerIpAndWrongPasswordsDoNotTripTheBreaker() {
        LOGIN_STATUS.set(401);
        for (int i = 1; i <= 20; i++) {
            client.post().uri("/auth/login").exchange().expectStatus().isUnauthorized();
        }
        client.post().uri("/auth/login").exchange().expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(LOGIN_CALLS).hasValue(20);
    }

    @Test
    void loginAndRegistrationShareTheAnonymousQuota() {
        LOGIN_STATUS.set(401);
        for (int i = 0; i < 10; i++) {
            client.post().uri("/auth/login").exchange().expectStatus().isUnauthorized();
            client.post().uri("/auth/register").exchange().expectStatus().isAccepted();
        }
        client.post().uri("/auth/register").exchange()
                .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
                .expectHeader().value("Retry-After", v -> assertThat(Integer.parseInt(v)).isBetween(1, 60));
        client.post().uri("/auth/login").exchange().expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void loginCircuitUsesTheReportedPolicyAndOpensAtFiveFailuresOutOfTen() {
        LOGIN_STATUS.set(401);
        for (int i = 0; i < 5; i++) {
            client.post().uri("/auth/login").exchange().expectStatus().isUnauthorized();
        }
        var registry = circuitBreakers.getCircuitBreakerRegistry();
        var breaker = registry.find("login").orElseThrow();
        var config = breaker.getCircuitBreakerConfig();
        assertThat(config.getSlidingWindowType()).isEqualTo(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED);
        assertThat(config.getSlidingWindowSize()).isEqualTo(10);
        assertThat(config.getMinimumNumberOfCalls()).isEqualTo(10);
        assertThat(config.getFailureRateThreshold()).isEqualTo(50);
        assertThat(config.getWaitIntervalFunctionInOpenState().apply(1)).isEqualTo(Duration.ofSeconds(30).toMillis());
        assertThat(config.getPermittedNumberOfCallsInHalfOpenState()).isEqualTo(3);
        assertThat(breaker.getMetrics().getNumberOfFailedCalls()).isZero();

        LOGIN_STATUS.set(503);
        for (int i = 0; i < 4; i++) {
            client.post().uri("/auth/login").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        client.post().uri("/auth/login").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        LOGIN_STATUS.set(200);
        client.post().uri("/auth/login").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(LOGIN_CALLS).hasValue(10);
    }

    @Test
    void loginCircuitOpensAfterServerErrorsAndAnswers503() {
        LOGIN_STATUS.set(500);
        for (int i = 1; i <= 10; i++) {
            client.post().uri("/auth/login").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }
        LOGIN_STATUS.set(200);
        client.post().uri("/auth/login").exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectBody().jsonPath("$.error.code").isEqualTo("SERVICE_UNAVAILABLE");
        assertThat(LOGIN_CALLS).hasValue(10); // open circuit: the service was not called again
    }

    @Test
    void loginCircuitWaitsThenClosesAfterThreeSuccessfulProbes() {
        LOGIN_STATUS.set(503);
        client.post().uri("/auth/login").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE).expectBody();
        var breaker = circuitBreakers.getCircuitBreakerRegistry().find("login").orElseThrow();
        var opened = new AtomicLong();
        var halfOpen = new AtomicLong();
        breaker.getEventPublisher().onStateTransition(event -> {
            switch (event.getStateTransition().getToState()) {
                case OPEN -> opened.set(System.nanoTime());
                case HALF_OPEN -> halfOpen.set(System.nanoTime());
                default -> { }
            }
        });
        for (int i = 1; i < 10; i++) {
            client.post().uri("/auth/login").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE).expectBody();
        }
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        LOGIN_STATUS.set(200);
        // A healthy backend alone must not bypass the 30-second OPEN interval.
        client.post().uri("/auth/login").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE).expectBody();
        assertThat(LOGIN_CALLS).hasValue(10);
        await().atMost(Duration.ofSeconds(45)).untilAsserted(() -> {
            assertThat(halfOpen.get()).isNotZero();
            assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.HALF_OPEN);
        });
        // Measure breaker events, not when the HTTP client finished reading a fallback response.
        assertThat(opened.get()).isNotZero();
        assertThat(Duration.ofNanos(halfOpen.get() - opened.get())).isGreaterThanOrEqualTo(Duration.ofSeconds(29));

        for (int i = 0; i < 2; i++) {
            client.post().uri("/auth/login").exchange().expectStatus().isOk();
            assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.HALF_OPEN);
        }
        client.post().uri("/auth/login").exchange().expectStatus().isOk();
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(LOGIN_CALLS).hasValue(13);
    }

    @Test
    void serviceWithoutInstancesGetsAControlled503() {
        client.get().uri("/discounts/ping").exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectBody()
                .jsonPath("$.error.code").isEqualTo("SERVICE_UNAVAILABLE")
                .jsonPath("$.error.httpStatus").isEqualTo(503);
    }

    @Test
    void unknownPathIs404InTheStandardFormat() {
        client.get().uri("/nowhere").exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.error.code").isEqualTo("RESOURCE_NOT_FOUND");
    }

    @Test
    void corsAllowsOnlyTheFrontendOrigin() {
        client.options().uri("/bookings/ping")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173")
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true");

        client.options().uri("/bookings/ping")
                .header(HttpHeaders.ORIGIN, "http://evil.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isForbidden();
    }
}
