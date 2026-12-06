package com.roomscanner.pp.common.kafka.consumer;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Final outcomes of requests this service answered, so a resend is replayed instead of processed again
 * (04-kafka.md §4). Key: {@code processed:{source}:{type}:{correlationId}}, kept 24 h.
 *
 * <p>Only final outcomes (success or a non-retryable error) are stored. Writes still need their own durable
 * idempotency record, because this cache expires.
 */
public interface ProcessedStore {

    Duration TTL = Duration.ofHours(24);

    Optional<StoredOutcome> find(String source, String type, UUID correlationId);

    void save(String source, String type, UUID correlationId, StoredOutcome outcome);

    static String key(String source, String type, UUID correlationId) {
        return "processed:" + source + ":" + type + ":" + correlationId;
    }
}
