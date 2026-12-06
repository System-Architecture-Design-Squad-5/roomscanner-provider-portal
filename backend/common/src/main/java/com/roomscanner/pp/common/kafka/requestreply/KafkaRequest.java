package com.roomscanner.pp.common.kafka.requestreply;

import java.util.Objects;
import java.util.UUID;

/**
 * One logical request to send with {@link KafkaRequester}.
 *
 * @param topic request topic, e.g. {@code rs.membership.request.v1}
 * @param replyTo the paired response topic, e.g. {@code rs.membership.response.v1}
 * @param type request type, e.g. {@code GET_MEMBERSHIP}
 * @param key record key from the contract's topic table (e.g. {@code customerId})
 * @param payload request body
 * @param policy see {@link RetryBudget}
 * @param traceId {@code null} = the current trace
 * @param idempotencyKey only for write types
 */
public record KafkaRequest(String topic, String replyTo, String type, String key, Object payload, RetryPolicy policy,
        UUID traceId, UUID idempotencyKey) {

    public KafkaRequest {
        Objects.requireNonNull(topic, "topic");
        Objects.requireNonNull(replyTo, "replyTo");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(payload, "payload");
        Objects.requireNonNull(policy, "policy");
    }

    public static KafkaRequest of(String topic, String replyTo, String type, String key, Object payload,
            RetryBudget budget) {
        return new KafkaRequest(topic, replyTo, type, key, payload, budget.policy(), null, null);
    }

    public KafkaRequest withTraceId(UUID newTraceId) {
        return new KafkaRequest(topic, replyTo, type, key, payload, policy, newTraceId, idempotencyKey);
    }

    public KafkaRequest withIdempotencyKey(UUID key) {
        return new KafkaRequest(topic, replyTo, type, this.key, payload, policy, traceId, key);
    }

    public KafkaRequest withPolicy(RetryPolicy newPolicy) {
        return new KafkaRequest(topic, replyTo, type, key, payload, newPolicy, traceId, idempotencyKey);
    }
}
