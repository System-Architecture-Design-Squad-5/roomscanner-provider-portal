package com.roomscanner.pp.account.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class LoginRoutingTest {

    private static final String EMAIL = "hotel@example.com";
    private static final String CACHE_KEY = "shard:email:" + EMAIL;
    private final LoginLocation location = new LoginLocation(UUID.randomUUID(), 0);

    @Mock
    LoginDirectory directory;

    @Mock
    StringRedisTemplate redis;

    @Mock
    ValueOperations<String, String> values;

    @Test
    void invalidIdentifierDoesNotLookUpAnything() {
        assertThat(routing().resolve("not an identifier")).isEmpty();
        verifyNoInteractions(directory, redis);
    }

    @Test
    void cachedLocationDoesNotReadTheGlobalDirectory() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(CACHE_KEY)).thenReturn(location.providerId() + ":0");

        assertThat(routing().resolve(EMAIL).orElseThrow().location()).isEqualTo(location);
        verifyNoInteractions(directory);
    }

    @Test
    void cacheReadAndWriteFailuresStillReturnTheAuthoritativeLocation() {
        var unavailable = new RedisConnectionFailureException("test outage");
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(CACHE_KEY)).thenThrow(unavailable);
        doThrow(unavailable).when(values).set(CACHE_KEY, location.providerId() + ":0", Duration.ofMinutes(5));
        when(directory.find(LocalLoginIdentifier.parse(EMAIL).orElseThrow())).thenReturn(Optional.of(location));

        var target = routing().resolve(EMAIL).orElseThrow();
        assertThat(target.location()).isEqualTo(location);
        assertThat(target.cached()).isFalse();
    }

    private LoginRouting routing() {
        return new LoginRouting(directory, new LoginRouteCache(redis));
    }
}
