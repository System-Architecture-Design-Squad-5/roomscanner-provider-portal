package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.config.OutboxProperties;
import com.roomscanner.pp.booking.domain.OutboxEvent;
import com.roomscanner.pp.booking.integration.OutboxSender;
import com.roomscanner.pp.booking.repository.OutboxEventRepository;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * OutboxPublisher (T44, #266): publishes queued booking events, oldest first, waiting for Kafka's acknowledgement
 * of each before marking it and sending the next (PP-04 "Ordering").
 *
 * <ul>
 *   <li><b>One relay at a time:</b> each poll takes the shard's Postgres advisory lock for its transaction. The
 *       other booking instance skips that shard, so a booking's events never go out of order. If the relaying
 *       instance dies, its connection closes, the lock is released and the other instance carries on
 *       (PP-BOOK-U01).</li>
 *   <li><b>Kafka down:</b> the first failed send ends the poll, so nothing behind it overtakes it. The event keeps
 *       its place and is retried on the next poll; after a restart, unpublished events are simply still
 *       there.</li>
 *   <li><b>At least once:</b> an event Kafka took but that wasn't marked (the instance died in between) is sent
 *       again. CP ignores a repeated {@code eventId}.</li>
 * </ul>
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository outbox;
    private final OutboxSender sender;
    private final OutboxProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;

    OutboxRelay(OutboxEventRepository outbox, OutboxSender sender, OutboxProperties properties,
                TransactionTemplate tx, Clock clock) {
        this.outbox = outbox;
        this.sender = sender;
        this.properties = properties;
        this.tx = tx;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "${pp.booking.outbox.poll-interval:1s}",
            fixedDelayString = "${pp.booking.outbox.poll-interval:1s}")
    void poll() {
        if (properties.relayEnabled()) {
            for (String shard : CountryShards.SHARDS) {
                relay(shard);
            }
        }
    }

    /**
     * Publishes the shard's waiting events, unless another instance is already doing so.
     *
     * @return how many events were published
     */
    public int relay(String shard) {
        Integer sent = ShardContext.call(shard, () -> tx.execute(status -> {
            if (!outbox.tryRelayLock(lockKey(shard))) {
                return 0;
            }
            List<OutboxEvent> batch = outbox.findByPublishedAtIsNullOrderByIdAsc(Limit.of(properties.batchSize()));
            int published = 0;
            for (OutboxEvent event : batch) {
                try {
                    sender.send(event.getTopic(), event.getMessageKey(), event.getEnvelope());
                } catch (OutboxSender.SendFailedException e) {
                    event.failed(e.getMessage());
                    log.warn("Could not publish {} {} for booking {} (attempt {}); retrying on the next poll: {}",
                            event.getEventType(), event.getEventId(), event.getBookingId(), event.getAttempts(),
                            e.getMessage());
                    break;
                }
                event.published(clock.instant());
                published++;
            }
            return published;
        }));
        return sent == null ? 0 : sent;
    }

    /** One advisory lock per shard: both shards live in the same database. */
    static long lockKey(String shard) {
        return 0x6F7574626F78L ^ shard.hashCode();     // "outbox" ^ shard
    }
}
