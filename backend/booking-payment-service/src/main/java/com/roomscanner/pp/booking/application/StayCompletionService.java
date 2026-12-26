package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.application.dto.BookingEvents;
import com.roomscanner.pp.booking.config.CompletionProperties;
import com.roomscanner.pp.booking.config.OutboxProperties;
import com.roomscanner.pp.booking.domain.ActorType;
import com.roomscanner.pp.booking.domain.Booking;
import com.roomscanner.pp.booking.domain.BookingStatusHistory;
import com.roomscanner.pp.booking.repository.BookingRepository;
import com.roomscanner.pp.booking.repository.BookingStatusHistoryRepository;
import com.roomscanner.pp.common.sharding.ShardContext;
import com.roomscanner.pp.common.types.BookingStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Completes confirmed stays after checkout (#289; PP-03 lifecycle {@code CONFIRMED → COMPLETED}, PP-04
 * {@code BOOKING_COMPLETED}: the nightly job at 02:00 branch local time).
 *
 * <p>A stay is due from 02:00 in its branch's time zone on the day after its checkout date. The job runs every 15
 * minutes and completes every stay that is due by then, so it runs at 02:00 in Vietnam and Singapore alike and
 * catches up after an instance was down. Each stay completes in its own transaction: lock the booking, check it is
 * still {@code CONFIRMED}, record {@code COMPLETED} with a status history row and queue {@code BOOKING_COMPLETED} in
 * the outbox. Both booking instances run the job; the booking lock and the status check complete a stay once.
 *
 * <p>Completion moves no money: the escrow release belongs to approval, and the payment is left as it is.
 */
@Service
public class StayCompletionService {

    private static final Logger log = LoggerFactory.getLogger(StayCompletionService.class);

    private final BookingRepository bookings;
    private final BookingStatusHistoryRepository history;
    private final BookingOutbox outbox;
    private final CompletionProperties properties;
    private final OutboxProperties outboxProperties;
    private final TransactionTemplate tx;
    private final Clock clock;

    StayCompletionService(BookingRepository bookings, BookingStatusHistoryRepository history, BookingOutbox outbox,
                          CompletionProperties properties, OutboxProperties outboxProperties, TransactionTemplate tx,
                          Clock clock) {
        this.bookings = bookings;
        this.history = history;
        this.outbox = outbox;
        this.properties = properties;
        this.outboxProperties = outboxProperties;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * Completes every confirmed stay that is due, in each shard.
     *
     * @return how many stays this run completed
     */
    @Scheduled(cron = "${pp.booking.completion.cron:0 */15 * * * *}")
    public int completeStays() {
        int completed = 0;
        for (String shard : CountryShards.SHARDS) {
            completed += completeStays(shard);
        }
        if (completed > 0) {
            log.info("Completed {} stays after checkout", completed);
        }
        return completed;
    }

    private int completeStays(String shard) {
        Instant now = clock.instant();
        int runAtSeconds = properties.runAt().toSecondOfDay();
        int completed = 0;
        while (true) {
            List<UUID> due = ShardContext.call(shard, () -> tx.execute(status ->
                    bookings.findStaysToComplete(now, runAtSeconds, properties.batchSize())));
            int completedNow = 0;
            for (UUID bookingId : due == null ? List.<UUID>of() : due) {
                try {
                    if (complete(shard, bookingId, now)) {
                        completedNow++;
                    }
                } catch (RuntimeException e) {
                    log.warn("Could not complete booking {}; trying again at the next run", bookingId, e);
                }
            }
            completed += completedNow;
            // A full batch may have more behind it. Stop when one made no progress: what is left is waiting.
            if (due == null || due.size() < properties.batchSize() || completedNow == 0) {
                return completed;
            }
        }
    }

    /** Completes one stay if it is still confirmed. */
    private boolean complete(String shard, UUID bookingId, Instant now) {
        return Boolean.TRUE.equals(ShardContext.call(shard, () -> tx.execute(status -> {
            Booking booking = bookings.lockById(bookingId).orElse(null);
            if (booking == null || booking.getStatus() != BookingStatus.CONFIRMED) {
                return false;       // the other instance completed it, or it was cancelled meanwhile
            }
            if (approvalStillFinishing(booking, now)) {
                // CP must see BOOKING_CONFIRMED before BOOKING_COMPLETED: ApprovalService.recoverApprovals queues
                // it first, and the next run completes the stay.
                return false;
            }
            booking.complete(now);
            history.save(new BookingStatusHistory(bookingId, BookingStatus.COMPLETED, ActorType.SYSTEM, null, now));
            outbox.statusEvent(bookingId, BookingEvents.BOOKING_COMPLETED, null);
            return true;
        })));
    }

    /**
     * An approval whose confirmation isn't queued yet, within the window in which approval recovery still queues it.
     * Bookings confirmed before the outbox existed (V6) are older and complete as usual.
     */
    private boolean approvalStillFinishing(Booking booking, Instant now) {
        return booking.getUpdatedAt().isAfter(now.minus(outboxProperties.recoveryWindow()))
                && !outbox.queued(booking.getBookingId(), BookingEvents.BOOKING_CONFIRMED);
    }
}
