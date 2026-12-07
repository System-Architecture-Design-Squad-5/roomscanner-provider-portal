package com.roomscanner.pp.common.kafka.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;

/** {@link ProcessedStore} on Cache Redis, one JSON string per key. */
public class RedisProcessedStore implements ProcessedStore {

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public RedisProcessedStore(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    @Override
    public Optional<StoredOutcome> find(String source, String type, UUID correlationId) {
        String json = redis.opsForValue().get(ProcessedStore.key(source, type, correlationId));
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(mapper.readValue(json, StoredOutcome.class));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Corrupt processed record " + correlationId, e);
        }
    }

    @Override
    public void save(String source, String type, UUID correlationId, StoredOutcome outcome) {
        try {
            redis.opsForValue().set(ProcessedStore.key(source, type, correlationId),
                    mapper.writeValueAsString(outcome), TTL);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
