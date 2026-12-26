package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.application.dto.BookingDecisions;
import com.roomscanner.pp.booking.application.dto.BookingEvents;
import com.roomscanner.pp.booking.config.OutboxProperties;
import com.roomscanner.pp.booking.domain.ActorType;
import com.roomscanner.pp.booking.domain.Booking;
import com.roomscanner.pp.booking.domain.BookingStatusHistory;
import com.roomscanner.pp.booking.domain.Payment;
import com.roomscanner.pp.booking.domain.Quote;
import com.roomscanner.pp.booking.domain.RoomInventory;
import com.roomscanner.pp.booking.integration.EscrowTransfers;
import com.roomscanner.pp.booking.repository.BookingRepository;
import com.roomscanner.pp.booking.repository.BookingStatusHistoryRepository;
import com.roomscanner.pp.booking.repository.PaymentRepository;
import com.roomscanner.pp.booking.repository.QuoteRepository;
import com.roomscanner.pp.booking.repository.RoomInventoryRepository;
import com.roomscanner.pp.common.sharding.ShardContext;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.EscrowReleaseStatus;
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
 * ApprovalService (T44): the receptionist approves a {@code PENDING_APPROVAL} booking (PP-03: only the receptionist,
 * only through the PP frontend; there is no partner message for approval). Approval never charges the customer
 * again.
 *
 * <p>Approval and the escrow release are separate (PP-05; the T44 approval trace):
 * <ol>
 *   <li><b>Tx 1:</b> lock the booking, record {@code CONFIRMED} and, for ESCROW, {@code RELEASE_PENDING}.</li>
 *   <li><b>Outside any transaction:</b> attempt the transfer to the provider ({@link EscrowTransfers}; Stripe in
 *       #207, pending until then).</li>
 *   <li><b>Tx 2:</b> lock and re-read the booking. Still {@code CONFIRMED}: record what the attempt found and
 *       queue {@code BOOKING_CONFIRMED} with it, once. Cancelled meanwhile: record the result against the
 *       cancelled booking and queue no confirmation; the cancellation reports the money.</li>
 * </ol>
 * If the instance dies between Tx 1 and Tx 2, {@link #recoverApprovals} completes the approval later, on either
 * instance.
 */
@Service
public class ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);

    private final BookingAccess access;
    private final BookingRepository bookings;
    private final QuoteRepository quotes;
    private final RoomInventoryRepository rooms;
    private final PaymentRepository payments;
    private final BookingStatusHistoryRepository history;
    private final BookingOutbox outbox;
    private final EscrowTransfers transfers;
    private final OutboxProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;

    @SuppressWarnings("java:S107") // a Spring service's collaborators
    ApprovalService(BookingAccess access, BookingRepository bookings, QuoteRepository quotes,
                    RoomInventoryRepository rooms, PaymentRepository payments,
                    BookingStatusHistoryRepository history, BookingOutbox outbox, EscrowTransfers transfers,
                    OutboxProperties properties, TransactionTemplate tx, Clock clock) {
        this.access = access;
        this.bookings = bookings;
        this.quotes = quotes;
        this.rooms = rooms;
        this.payments = payments;
        this.history = history;
        this.outbox = outbox;
        this.transfers = transfers;
        this.properties = properties;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * Approves the provider's booking, attempts the escrow release and queues {@code BOOKING_CONFIRMED}.
     *
     * @throws com.roomscanner.pp.common.error.ApiException {@code RESOURCE_NOT_FOUND} if there is no such booking
     *         or it is another provider's; {@code STATE_CONFLICT} unless it is {@code PENDING_APPROVAL}
     */
    public BookingDecisions.Outcome approve(UUID providerId, UUID bookingId) {
        String shard = access.shardOf(bookingId);
        ShardContext.run(shard, () -> tx.executeWithoutResult(status -> {
            // The booking lock serialises approval with cancellation (PP-05: one booking lock for both).
            Booking booking = bookings.lockById(bookingId).orElseThrow(BookingAccess::notFound);
            Quote quote = quotes.findById(booking.getQuoteId()).orElseThrow(BookingAccess::notFound);
            RoomInventory room = rooms.findById(quote.getRoomId()).orElseThrow(BookingAccess::notFound);
            access.branchOwnedBy(providerId, room);     // before any state check: others learn nothing

            if (booking.getStatus() != BookingStatus.PENDING_APPROVAL) {
                throw BookingAccess.stateConflict(booking, "approved");
            }
            Instant now = clock.instant();
            booking.confirm(now);
            payments.findById(quote.getQuoteId()).ifPresent(Payment::approved);
            history.save(new BookingStatusHistory(bookingId, BookingStatus.CONFIRMED, ActorType.RECEPTIONIST, null,
                    now));
        }));
        return completeApproval(shard, bookingId);
    }

    /**
     * Steps 2 and 3 for a recorded approval. Safe to run more than once: a confirmation is queued at most once,
     * and a release that is no longer pending isn't attempted again.
     */
    BookingDecisions.Outcome completeApproval(String shard, UUID bookingId) {
        EscrowTransfers.Release release = ShardContext.call(shard, () -> tx.execute(status -> {
            Booking booking = bookings.findById(bookingId).orElseThrow(BookingAccess::notFound);
            Quote quote = quotes.findById(booking.getQuoteId()).orElseThrow(BookingAccess::notFound);
            Payment payment = payments.findById(quote.getQuoteId()).orElseThrow();
            boolean releasable = booking.getStatus() == BookingStatus.CONFIRMED
                    && payment.getEscrowStatus() == EscrowReleaseStatus.RELEASE_PENDING;
            return releasable ? new EscrowTransfers.Release(bookingId, bookingId + ":release",
                    payment.getChargeReference(), payment.getAmountMinor(), "USD", quote.getPayeeAccountId())
                    : null;
        }));
        EscrowTransfers.Result observed = release == null ? null : attempt(release);

        return ShardContext.call(shard, () -> tx.execute(status -> {
            Booking booking = bookings.lockById(bookingId).orElseThrow(BookingAccess::notFound);
            Quote quote = quotes.findById(booking.getQuoteId()).orElseThrow(BookingAccess::notFound);
            boolean releaseChanged = false;
            if (observed != null) {
                Payment payment = payments.findById(quote.getQuoteId()).orElseThrow();
                EscrowReleaseStatus before = payment.getEscrowStatus();
                payment.releaseObserved(observed.status(), observed.transferReference());
                releaseChanged = payment.getEscrowStatus() != before;
            }
            if (booking.getStatus() == BookingStatus.CONFIRMED) {
                if (!outbox.queued(bookingId, BookingEvents.BOOKING_CONFIRMED)) {
                    // the confirmation carries the release state as observed (PP-05)
                    outbox.statusEvent(bookingId, BookingEvents.BOOKING_CONFIRMED, null);
                } else if (releaseChanged) {
                    // CP was told RELEASE_PENDING by an earlier confirmation (e.g. before a recovery)
                    outbox.statusEvent(bookingId, BookingEvents.ESCROW_RELEASE_UPDATED, null);
                }
            }
            // Cancelled meanwhile: the result is recorded above and no confirmation goes out. A transfer that went
            // through is reversed with the refund (#243), which reports the money to CP.
            return access.outcome(booking, quote);
        }));
    }

    /**
     * Completes approvals whose confirmation was never queued, e.g. because the instance stopped between Tx 1 and
     * Tx 2. Runs on both instances; the booking lock and the queued-once check make that safe. Only approvals from
     * the last {@code recoveryWindow} count, so bookings confirmed before the outbox existed aren't announced.
     *
     * @return how many approvals it completed
     */
    @Scheduled(initialDelayString = "${pp.booking.outbox.recovery-interval:1m}",
            fixedDelayString = "${pp.booking.outbox.recovery-interval:1m}")
    public int recoverApprovals() {
        int recovered = 0;
        Instant now = clock.instant();
        Instant before = now.minus(properties.recoveryAfter());
        Instant since = now.minus(properties.recoveryWindow());
        for (String shard : CountryShards.SHARDS) {
            List<UUID> stuck = ShardContext.call(shard, () -> tx.execute(status ->
                    bookings.findConfirmedWithoutEvent(BookingEvents.BOOKING_CONFIRMED, since, before)));
            for (UUID bookingId : stuck == null ? List.<UUID>of() : stuck) {
                try {
                    completeApproval(shard, bookingId);
                    recovered++;
                } catch (RuntimeException e) {
                    log.warn("Could not complete the approval of booking {}; trying again later", bookingId, e);
                }
            }
        }
        return recovered;
    }

    /** A failed or crashed attempt leaves the release pending; it never undoes the approval (PP-05). */
    private EscrowTransfers.Result attempt(EscrowTransfers.Release release) {
        try {
            return transfers.release(release);
        } catch (RuntimeException e) {
            log.warn("Escrow release for booking {} failed with an unknown result; it stays pending",
                    release.bookingId(), e);
            return EscrowTransfers.Result.pending();
        }
    }
}
