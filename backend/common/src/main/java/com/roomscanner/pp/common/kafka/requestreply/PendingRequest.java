package com.roomscanner.pp.common.kafka.requestreply;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * The shared record of a request that is waiting for its reply (04-kafka.md §3), as stored under
 * {@code pending:{source}:{type}:{correlationId}}.
 *
 * @param sentMessageIds every attempt's {@code messageId}; a reply must name one of them as {@code causationId}
 * @param result the final reply envelope (JSON) once any instance has received it, else {@code null}
 */
public record PendingRequest(
        String source,
        String type,
        UUID correlationId,
        String expectedResponseType,
        String expectedResponder,
        UUID traceId,
        UUID idempotencyKey,
        Instant deadline,
        JsonNode originalPayload,
        String waiterInstanceId,
        Set<UUID> sentMessageIds,
        String result) {

    public String key() {
        return PendingStore.key(source, type, correlationId);
    }
}
