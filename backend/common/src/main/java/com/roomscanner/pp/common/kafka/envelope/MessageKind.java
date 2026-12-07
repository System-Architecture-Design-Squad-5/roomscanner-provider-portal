package com.roomscanner.pp.common.kafka.envelope;

/**
 * Which envelope rules apply. Requests need {@code replyTo}, {@code attempt} and {@code deadline};
 * responses need {@code causationId} and {@code status}; one-way events have none of these.
 */
public enum MessageKind {
    REQUEST,
    RESPONSE,
    EVENT
}
