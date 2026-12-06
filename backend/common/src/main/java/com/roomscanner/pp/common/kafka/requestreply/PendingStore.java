package com.roomscanner.pp.common.kafka.requestreply;

import java.util.Optional;
import java.util.UUID;

/**
 * Shared pending-request records, so whichever instance consumes a reply can hand it to the instance that
 * is waiting (04-kafka.md §3). Each record expires 60 s after the request's deadline.
 */
public interface PendingStore {

    /** Stores a new record; {@code sentMessageIds} and {@code result} are ignored. */
    void create(PendingRequest request);

    void addSentMessage(String key, UUID messageId);

    /** Stores the final reply envelope JSON. */
    void storeResult(String key, String responseJson);

    Optional<PendingRequest> find(String key);

    /** Only the stored final reply, if any. Cheaper than {@link #find} for polling. */
    Optional<String> findResult(String key);

    void delete(String key);

    static String key(String source, String type, UUID correlationId) {
        return "pending:" + source + ":" + type + ":" + correlationId;
    }
}
