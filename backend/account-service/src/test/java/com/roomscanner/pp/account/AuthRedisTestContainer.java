package com.roomscanner.pp.account;

import java.nio.file.Files;
import java.nio.file.Path;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.MountableFile;

/** Starts Redis with the deployment ACL, rendering script, and append-only persistence enabled. */
public final class AuthRedisTestContainer {

    public static final String ACCOUNT_PASSWORD = "accountTest";
    public static final String ADMIN_PASSWORD = "adminTest";
    public static final String GATEWAY_PASSWORD = "gatewayTest";

    private AuthRedisTestContainer() { }

    public static GenericContainer<?> create() {
        Path config = findRedisConfig();
        return new GenericContainer<>("redis:7-alpine")
                .withCopyFileToContainer(MountableFile.forHostPath(config.resolve("render-acl.sh")), "/tmp/render-acl.sh")
                .withCopyFileToContainer(MountableFile.forHostPath(config.resolve("auth-redis.acl.template")),
                        "/tmp/auth-redis.acl.template")
                .withEnv("AUTH_REDIS_ACCOUNT_PASSWORD", ACCOUNT_PASSWORD)
                .withEnv("AUTH_REDIS_GATEWAY_PASSWORD", GATEWAY_PASSWORD)
                .withEnv("REDIS_ADMIN_PASSWORD", ADMIN_PASSWORD)
                .withCommand("sh", "/tmp/render-acl.sh", "/tmp/auth-redis.acl.template", "--appendonly", "yes")
                .withExposedPorts(6379);
    }

    private static Path findRedisConfig() {
        for (Path base = Path.of("").toAbsolutePath(); base != null; base = base.getParent()) {
            Path config = base.resolve("infra/redis");
            if (Files.isRegularFile(config.resolve("auth-redis.acl.template"))) {
                return config;
            }
        }
        throw new IllegalStateException("Cannot find the Auth Redis ACL template");
    }
}
