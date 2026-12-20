package com.roomscanner.pp.account.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.dockerjava.api.model.ExposedPort;
import com.roomscanner.pp.account.AuthRedisTestContainer;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class AuthRedisPersistenceIT {

    @Container
    @SuppressWarnings("resource") // Testcontainers owns the lifecycle.
    static final GenericContainer<?> REDIS = AuthRedisTestContainer.create();

    @Test
    void restartReplaysBothLocksAndPendingFailuresWithoutAllowingAnonymousAccess() throws Exception {
        UUID locked = UUID.randomUUID();
        UUID pending = UUID.randomUUID();
        withLockout(lockout -> {
            for (int i = 0; i < 4; i++) {
                assertThat(lockout.recordFailure(locked)).isFalse();
                assertThat(lockout.recordFailure(pending)).isFalse();
            }
            assertThat(lockout.recordFailure(locked)).isTrue();
        });

        REDIS.getDockerClient().restartContainerCmd(REDIS.getContainerId()).exec();
        await().atMost(Duration.ofSeconds(15)).until(() -> REDIS.execInContainer("sh", "-c",
                "REDISCLI_AUTH=\"$AUTH_REDIS_ACCOUNT_PASSWORD\" redis-cli -e --user account-service ping")
                .getStdout().strip().equals("PONG"));
        var anonymousPing = REDIS.execInContainer("redis-cli", "-e", "ping");
        assertThat(anonymousPing.getExitCode()).isNotZero();
        assertThat(anonymousPing.getStdout() + anonymousPing.getStderr()).contains("NOAUTH");

        withLockout(lockout -> {
            assertThat(lockout.isLocked(locked)).isTrue();
            assertThat(lockout.isLocked(pending)).isFalse();
            assertThat(lockout.recordFailure(pending)).isTrue();
        });
    }

    private static void withLockout(Consumer<AccountLockout> useLockout) {
        // Docker may assign a different ephemeral host port after a container restart.
        var binding = REDIS.getCurrentContainerInfo().getNetworkSettings().getPorts().getBindings()
                .get(ExposedPort.tcp(6379))[0];
        var config = new RedisStandaloneConfiguration(REDIS.getHost(), Integer.parseInt(binding.getHostPortSpec()));
        config.setUsername("account-service");
        config.setPassword(AuthRedisTestContainer.ACCOUNT_PASSWORD);
        var connections = new LettuceConnectionFactory(config);
        connections.afterPropertiesSet();
        try {
            useLockout.accept(new AccountLockout(new StringRedisTemplate(connections)));
        } finally {
            connections.destroy();
        }
    }
}
