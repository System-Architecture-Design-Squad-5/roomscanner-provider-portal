package com.roomscanner.pp.common.kafka.consumer;

import com.roomscanner.pp.common.kafka.envelope.MessageKind;
import java.util.Objects;
import java.util.Set;

/**
 * What a topic may carry: which {@code source}, which message {@code type}s and, for requests, which
 * {@code replyTo}. A message that breaks the rule is logged and dead-lettered (01-conventions.md §4).
 *
 * <pre>{@code
 * TopicRule.requests("rs.search.request.v1", "CP", "rs.search.response.v1",
 *         "SEARCH_PROVIDERS", "GET_BRANCH", "LIST_ROOMS", "GET_ROOM");
 * }</pre>
 */
public record TopicRule(String topic, MessageKind kind, Set<String> sources, Set<String> types, String replyTo) {

    public TopicRule {
        Objects.requireNonNull(topic, "topic");
        Objects.requireNonNull(kind, "kind");
        sources = Set.copyOf(sources);
        types = Set.copyOf(types);
        if (kind == MessageKind.REQUEST) {
            Objects.requireNonNull(replyTo, "replyTo is required for a request topic");
        }
    }

    public static TopicRule requests(String topic, String source, String replyTo, String... types) {
        return new TopicRule(topic, MessageKind.REQUEST, Set.of(source), Set.of(types), replyTo);
    }

    public static TopicRule responses(String topic, String source, String... types) {
        return new TopicRule(topic, MessageKind.RESPONSE, Set.of(source), Set.of(types), null);
    }

    public static TopicRule events(String topic, String source, String... types) {
        return new TopicRule(topic, MessageKind.EVENT, Set.of(source), Set.of(types), null);
    }
}
