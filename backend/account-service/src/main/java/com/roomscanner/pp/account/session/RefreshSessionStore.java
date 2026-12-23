package com.roomscanner.pp.account.session;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/** Stores only refresh digests and session metadata, not either of the bearer credentials. */
final class RefreshSessionStore {

    static final Duration LIFETIME = Duration.ofDays(7);
    private static final RedisScript<Long> CHANGE = RedisScript.of(
            new ClassPathResource("scripts/change_provider_session.lua"), Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    RefreshSessionStore(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    void create(UUID id, State state) {
        try {
            if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key(id), encode(state), LIFETIME))) {
                throw unavailable();
            }
        } catch (DataAccessException failed) {
            throw unavailable();
        }
    }

    Optional<Snapshot> find(RefreshCredential credential) {
        try {
            String encoded = redis.opsForValue().get(key(credential.sessionId()));
            if (encoded == null) {
                return Optional.empty();
            }
            State state = json.readValue(encoded, State.class);
            if (state == null || state.digest() == null || state.providerId() == null || state.accessId() == null) {
                throw unavailable();
            }
            return credential.matchesDigest(state.digest())
                    ? Optional.of(new Snapshot(encoded, state)) : Optional.empty();
        } catch (DataAccessException | JsonProcessingException failed) {
            throw unavailable();
        }
    }

    boolean rotate(UUID id, Snapshot current, State replacement) {
        return update(id, current, "rotate", encode(replacement));
    }

    boolean end(UUID id, Snapshot current) {
        return update(id, current, "logout", "");
    }

    private boolean update(UUID id, Snapshot current, String action, String replacement) {
        try {
            Long result = redis.execute(CHANGE, List.of(key(id), "revoked:" + current.state().accessId()),
                    current.encoded(), Long.toString(current.state().accessExpiryMillis()), action, replacement,
                    Long.toString(LIFETIME.toMillis()));
            if (Long.valueOf(1).equals(result)) {
                return true;
            }
            if (Long.valueOf(0).equals(result)) {
                return false;
            }
            throw unavailable();
        } catch (DataAccessException failed) {
            throw unavailable();
        }
    }

    private String encode(State state) {
        try {
            return json.writeValueAsString(state);
        } catch (JsonProcessingException failed) {
            throw unavailable();
        }
    }

    private static String key(UUID id) {
        return "refresh:{" + id + "}";
    }

    private static ApiException unavailable() {
        return new ApiException(CommonErrorCode.SERVICE_UNAVAILABLE, "Session storage is temporarily unavailable.");
    }

    record State(UUID providerId, String googleSubject, String digest, String accessId, long accessExpiryMillis) {
        @Override
        public String toString() {
            return "RefreshSessionState[redacted]";
        }
    }

    record Snapshot(String encoded, State state) {
        @Override
        public String toString() {
            return "RefreshSessionSnapshot[redacted]";
        }
    }
}
