package com.roomscanner.pp.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.cloud.gateway.support.ConfigurationService;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

class SlidingWindowRateLimiterTest {

    @Test
    void resetFailsClosedWhenRedisCannotEnforceTheLimitButExistingRoutesKeepTheirDefault() {
        var redis = mock(ReactiveStringRedisTemplate.class);
        doReturn(Flux.error(new DataAccessResourceFailureException("fixture Redis unavailable")))
                .when(redis).execute(ArgumentMatchers.<RedisScript<List<Long>>>any(), anyList(),
                        ArgumentMatchers.<List<?>>any());
        var limiter = new SlidingWindowRateLimiter(redis, mock(ConfigurationService.class), Clock.systemUTC());
        var reset = new SlidingWindowRateLimiter.Config();
        reset.setFailClosed(true);
        limiter.getConfig().put("reset", reset);
        limiter.getConfig().put("existing", new SlidingWindowRateLimiter.Config());

        StepVerifier.create(limiter.isAllowed("reset", "fixture-ip"))
                .expectErrorSatisfies(error -> assertThat(error).isInstanceOfSatisfying(ResponseStatusException.class,
                        unavailable -> assertThat(unavailable.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)))
                .verify();
        StepVerifier.create(limiter.isAllowed("existing", "fixture-ip"))
                .assertNext(response -> assertThat(response.isAllowed()).isTrue())
                .verifyComplete();
    }
}
