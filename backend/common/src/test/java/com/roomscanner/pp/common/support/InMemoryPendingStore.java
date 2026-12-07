package com.roomscanner.pp.common.support;

import com.roomscanner.pp.common.kafka.requestreply.PendingRequest;
import com.roomscanner.pp.common.kafka.requestreply.PendingStore;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Shared between "instances" in tests, like Redis. */
public class InMemoryPendingStore implements PendingStore {

    private final Map<String, PendingRequest> records = new ConcurrentHashMap<>();
    private final Map<String, Set<UUID>> sent = new ConcurrentHashMap<>();
    private final Map<String, String> results = new ConcurrentHashMap<>();

    @Override
    public void create(PendingRequest request) {
        records.put(request.key(), request);
        sent.put(request.key(), ConcurrentHashMap.newKeySet());
    }

    @Override
    public void addSentMessage(String key, UUID messageId) {
        sent.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(messageId);
    }

    @Override
    public void storeResult(String key, String responseJson) {
        if (records.containsKey(key)) {
            results.put(key, responseJson);
        }
    }

    @Override
    public Optional<PendingRequest> find(String key) {
        PendingRequest r = records.get(key);
        if (r == null) {
            return Optional.empty();
        }
        return Optional.of(new PendingRequest(r.source(), r.type(), r.correlationId(), r.expectedResponseType(),
                r.expectedResponder(), r.traceId(), r.idempotencyKey(), r.deadline(), r.originalPayload(),
                r.waiterInstanceId(), Set.copyOf(sent.getOrDefault(key, Set.of())), results.get(key)));
    }

    @Override
    public Optional<String> findResult(String key) {
        return Optional.ofNullable(results.get(key));
    }

    @Override
    public void delete(String key) {
        records.remove(key);
        sent.remove(key);
        results.remove(key);
    }

    public boolean contains(String key) {
        return records.containsKey(key);
    }
}
