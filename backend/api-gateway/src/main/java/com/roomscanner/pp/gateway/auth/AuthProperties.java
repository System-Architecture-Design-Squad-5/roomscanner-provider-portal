package com.roomscanner.pp.gateway.auth;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Access-token check at the gateway ({@code pp.gateway.auth.*}).
 *
 * <p>{@code enabled=false} lets every request through (stub until account-service issues tokens); the
 * {@code X-Provider-Id} header is still removed from incoming requests.
 */
@ConfigurationProperties("pp.gateway.auth")
public class AuthProperties {

    private boolean enabled;

    /** {@code JWE_ENCRYPTION_KEY}: base64 of a 256-bit key shared with account-service. */
    private String encryptionKey;

    /** Paths that need no token (login, register, activation, SSO callback, refresh, webhooks). */
    private List<String> publicPaths = new ArrayList<>();

    /** Auth Redis, read-only user {@code api-gateway}: {@code revoked:{jti}}. */
    private Redis redis = new Redis();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getEncryptionKey() {
        return encryptionKey;
    }

    public void setEncryptionKey(String encryptionKey) {
        this.encryptionKey = encryptionKey;
    }

    public List<String> getPublicPaths() {
        return publicPaths;
    }

    public void setPublicPaths(List<String> publicPaths) {
        this.publicPaths = publicPaths;
    }

    public Redis getRedis() {
        return redis;
    }

    public void setRedis(Redis redis) {
        this.redis = redis;
    }

    public static class Redis {
        private String host = "localhost";
        private int port = 6379;
        private String username;
        private String password;

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }
}
