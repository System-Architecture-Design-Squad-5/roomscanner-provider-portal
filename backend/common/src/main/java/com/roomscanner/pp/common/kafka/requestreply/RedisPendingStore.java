package com.roomscanner.pp.common.kafka.requestreply;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * {@link PendingStore} on Cache Redis. One hash per request, so the waiter (adding attempts) and a reply
 * consumer on another instance (storing the result) update separate fields and never overwrite each other.
 *
 * <pre>
 * pending:PP:GET_MEMBERSHIP:&lt;correlationId&gt;
 *   record         {"expectedResponseType": ..., "deadline": ..., ...}
 *   sent:&lt;uuid&gt;    "1"
 *   result         {...reply envelope...}
 * </pre>
 */
public class RedisPendingStore implements PendingStore {

    static final Duration GRACE = Duration.ofSeconds(60);
    private static final String RECORD = "record";
    private static final String RESULT = "result";
    private static final String SENT_PREFIX = "sent:";

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final Clock clock;

    public RedisPendingStore(StringRedisTemplate redis, ObjectMapper mapper, Clock clock) {
        this.redis = redis;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public void create(PendingRequest request) {
        ObjectNode record = mapper.valueToTree(request);
        record.remove("sentMessageIds");
        record.remove("result");
        String key = request.key();
        redis.opsForHash().put(key, RECORD, write(record));
        Duration ttl = Duration.between(Instant.now(clock), request.deadline()).plus(GRACE);
        redis.expire(key, ttl.isNegative() ? GRACE : ttl);
    }

    @Override
    public void addSentMessage(String key, UUID messageId) {
        redis.opsForHash().put(key, SENT_PREFIX + messageId, "1");
    }

    @Override
    public void storeResult(String key, String responseJson) {
        // Only if the record still exists: a late reply after expiry must not recreate a key without a TTL.
        if (Boolean.TRUE.equals(redis.opsForHash().hasKey(key, RECORD))) {
            redis.opsForHash().put(key, RESULT, responseJson);
        }
    }

    @Override
    public Optional<PendingRequest> find(String key) {
        Map<Object, Object> fields = redis.opsForHash().entries(key);
        Object record = fields.get(RECORD);
        if (record == null) {
            return Optional.empty();
        }
        try {
            ObjectNode node = (ObjectNode) mapper.readTree(record.toString());
            Set<UUID> sent = new HashSet<>();
            fields.keySet().stream()
                    .map(Object::toString)
                    .filter(f -> f.startsWith(SENT_PREFIX))
                    .forEach(f -> sent.add(UUID.fromString(f.substring(SENT_PREFIX.length()))));
            node.set("sentMessageIds", mapper.valueToTree(sent));
            Object result = fields.get(RESULT);
            if (result != null) {
                node.put("result", result.toString());
            }
            return Optional.of(mapper.treeToValue(node, PendingRequest.class));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Corrupt pending record " + key, e);
        }
    }

    @Override
    public Optional<String> findResult(String key) {
        Object result = redis.opsForHash().get(key, RESULT);
        return Optional.ofNullable(result).map(Object::toString);
    }

    @Override
    public void delete(String key) {
        redis.delete(key);
    }

    private String write(JsonNode node) {
        try {
            return mapper.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
