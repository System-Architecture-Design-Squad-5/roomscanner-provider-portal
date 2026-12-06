package com.roomscanner.pp.common.kafka.consumer;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeStatus;

/** A final business outcome kept for replay: the response type, status and payload. */
public record StoredOutcome(String responseType, EnvelopeStatus status, JsonNode payload) {
}
