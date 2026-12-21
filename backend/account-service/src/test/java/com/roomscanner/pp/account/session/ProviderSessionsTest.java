package com.roomscanner.pp.account.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class ProviderSessionsTest {

    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> values;

    @Test
    void unavailableStoreCannotReturnAnIssuedSession() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenThrow(new RedisConnectionFailureException("fixture outage"));
        var service = sessions();
        assertThatThrownBy(() -> service.startLocal(UUID.randomUUID())).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.errorCode()).isEqualTo(CommonErrorCode.SERVICE_UNAVAILABLE));
    }

    @Test
    void unavailableStoreCannotConfirmRefreshOrLogout() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenThrow(new RedisConnectionFailureException("fixture outage"));
        String cookie = RefreshCredential.issue(UUID.randomUUID()).value();
        var service = sessions();
        assertThatThrownBy(() -> service.refresh(cookie)).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.errorCode()).isEqualTo(CommonErrorCode.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> service.logout(cookie)).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.errorCode()).isEqualTo(CommonErrorCode.SERVICE_UNAVAILABLE));
    }

    private ProviderSessions sessions() {
        var issuer = new AccessTokenIssuer(Base64.getEncoder().encodeToString(new byte[32]), Clock.systemUTC());
        return new ProviderSessions(issuer, new RefreshSessionStore(redis, new ObjectMapper()));
    }
}
