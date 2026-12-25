package com.roomscanner.pp.account.login;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

@ExtendWith(MockitoExtension.class)
class AccountLockoutTest {

    private final UUID providerId = UUID.randomUUID();
    private final String locked = "lockout:{" + providerId + "}:locked";
    private final String failures = "lockout:{" + providerId + "}:failures";

    @Mock
    StringRedisTemplate redis;

    @Test
    void unconfirmedLockReadDoesNotMeanUnlocked() {
        when(redis.hasKey(locked)).thenReturn(null);
        assertThatThrownBy(() -> new AccountLockout(redis).isLocked(providerId))
                .isInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    void unknownScriptResultDoesNotMeanUnlocked() {
        when(redis.<Long>execute(any(), eq(List.of(failures, locked)), any(Object[].class)))
                .thenReturn(null).thenReturn(2L);
        var lockout = new AccountLockout(redis);
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> lockout.recordFailure(providerId))
                    .isInstanceOf(DataAccessResourceFailureException.class);
        }
    }

    @Test
    void unconfirmedResetCleanupIsReported() {
        when(redis.delete(List.of(failures, locked))).thenReturn(null);
        assertThatThrownBy(() -> new AccountLockout(redis).clearAfterPasswordReset(providerId))
                .isInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    void unavailableRedisDuringResetCleanupIsReported() {
        var outage = new RedisConnectionFailureException("test outage");
        when(redis.delete(anyList())).thenThrow(outage);
        assertThatThrownBy(() -> new AccountLockout(redis).clearAfterPasswordReset(providerId)).isSameAs(outage);
    }
}
