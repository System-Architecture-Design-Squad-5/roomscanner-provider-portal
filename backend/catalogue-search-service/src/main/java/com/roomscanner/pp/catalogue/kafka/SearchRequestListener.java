package com.roomscanner.pp.catalogue.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import com.roomscanner.pp.common.kafka.consumer.EnvelopeListenerSupport;
import com.roomscanner.pp.common.kafka.consumer.EnvelopeResponder;
import com.roomscanner.pp.common.kafka.consumer.Outcome;
import com.roomscanner.pp.common.kafka.consumer.TopicRule;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Answers CP's search requests (PP-01-search-and-catalogue.md). SKELETON: the catalogue has no data yet, so
 * {@code SEARCH_PROVIDERS} and {@code LIST_ROOMS} find nothing and {@code GET_BRANCH} / {@code GET_ROOM} answer
 * {@code RESOURCE_NOT_FOUND}. Replace each case with the real query; the envelope, reply and DLQ handling stay.
 */
@Component
public class SearchRequestListener {

    public static final String TOPIC = "rs.search.request.v1";
    static final TopicRule RULE = TopicRule.requests(TOPIC, "CP", "rs.search.response.v1",
            "SEARCH_PROVIDERS", "GET_BRANCH", "LIST_ROOMS", "GET_ROOM");

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 50;

    private final EnvelopeListenerSupport listenerSupport;
    private final EnvelopeResponder responder;

    public SearchRequestListener(EnvelopeListenerSupport listenerSupport, EnvelopeResponder responder) {
        this.listenerSupport = listenerSupport;
        this.responder = responder;
    }

    @KafkaListener(topics = TOPIC, groupId = "pp-search-service")
    void onSearchRequest(ConsumerRecord<String, String> record) {
        Envelope<JsonNode> request = listenerSupport.read(record, RULE); // invalid → 3 retries, then .dlq
        responder.respond(record, request, () -> switch (request.type()) {
            case "SEARCH_PROVIDERS" -> Outcome.ok(searchProviders(request.payload()));
            case "LIST_ROOMS" -> Outcome.ok(listRooms(request.payload()));
            case "GET_BRANCH" -> throw notFound(request.payload(), "branchId",
                    "The branch does not exist or has been archived.");
            case "GET_ROOM" -> throw notFound(request.payload(), "roomId",
                    "The room does not exist or has been archived.");
            default -> throw new IllegalStateException("TopicRule let through " + request.type());
        });
    }

    private static Map<String, Object> searchProviders(JsonNode payload) {
        required(payload, "city");
        Map<String, Object> applied = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> field : payload.properties()) {
            if (!field.getKey().equals("limit") && !field.getKey().equals("cursor")) {
                applied.put(field.getKey(), field.getValue());
            }
        }
        applied.putIfAbsent("matchMode", "ANY");
        return Map.of("items", List.of(), "pageInfo", pageInfo(payload), "appliedFilters", applied);
    }

    private static Map<String, Object> listRooms(JsonNode payload) {
        required(payload, "branchId");
        return Map.of("items", List.of(), "pageInfo", pageInfo(payload));
    }

    private static Map<String, Object> pageInfo(JsonNode payload) {
        int limit = payload.path("limit").asInt(DEFAULT_LIMIT);
        if (limit < 1 || limit > MAX_LIMIT) {
            throw validation("limit", "must be between 1 and " + MAX_LIMIT);
        }
        return Map.of("limit", limit, "hasMore", false);
    }

    private static ApiException notFound(JsonNode payload, String idField, String message) {
        required(payload, idField);
        return new ApiException(CommonErrorCode.RESOURCE_NOT_FOUND, message);
    }

    private static void required(JsonNode payload, String field) {
        if (!payload.hasNonNull(field) || payload.get(field).asText().isBlank()) {
            throw validation(field, "is required");
        }
    }

    private static ApiException validation(String field, String issue) {
        return new ApiException(CommonErrorCode.VALIDATION_ERROR, "The request contains invalid fields.",
                List.of(new ErrorDetail(field, issue)));
    }
}
