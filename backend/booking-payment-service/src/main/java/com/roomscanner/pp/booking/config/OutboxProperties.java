package com.roomscanner.pp.booking.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Outbox relay settings ({@code pp.booking.outbox.*}, #266).
 *
 * @param relayEnabled     {@code false} stops publishing (events still queue); tests without a broker use it
 * @param pollInterval     how often the relay looks for unpublished events
 * @param batchSize        at most this many events per shard per poll
 * @param sendTimeout      how long to wait for Kafka's acknowledgement of one event
 * @param recoveryInterval how often approvals whose confirmation was never queued are completed
 * @param recoveryAfter    an approval is only recovered once it is this old, so the request still running it wins
 * @param recoveryWindow   only approvals newer than this are recovered: a stuck one is retried every interval, and
 *                         bookings confirmed before the outbox existed (V6) are never announced again
 */
@ConfigurationProperties("pp.booking.outbox")
public record OutboxProperties(@DefaultValue("true") boolean relayEnabled,
                               @DefaultValue("1s") Duration pollInterval,
                               @DefaultValue("50") int batchSize,
                               @DefaultValue("10s") Duration sendTimeout,
                               @DefaultValue("1m") Duration recoveryInterval,
                               @DefaultValue("1m") Duration recoveryAfter,
                               @DefaultValue("1d") Duration recoveryWindow) {
}
