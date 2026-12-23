package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.application.dto.BookingDecisions;
import com.roomscanner.pp.booking.domain.ActorType;
import com.roomscanner.pp.booking.domain.Booking;
import com.roomscanner.pp.booking.domain.BookingStatusHistory;
import com.roomscanner.pp.booking.domain.Payment;
import com.roomscanner.pp.booking.domain.Quote;
import com.roomscanner.pp.booking.domain.RoomInventory;
import com.roomscanner.pp.booking.repository.BookingRepository;
import com.roomscanner.pp.booking.repository.BookingStatusHistoryRepository;
import com.roomscanner.pp.booking.repository.PaymentRepository;
import com.roomscanner.pp.booking.repository.QuoteRepository;
import com.roomscanner.pp.booking.repository.RoomInventoryRepository;
import com.roomscanner.pp.common.sharding.ShardContext;
import com.roomscanner.pp.common.types.BookingStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ApprovalService (T44): the receptionist approves a {@code PENDING_APPROVAL} booking (PP-03: only the receptionist,
 * only through the PP frontend; there is no partner message for approval). Approval never charges again. For
 * ESCROW the held money becomes {@code RELEASE_PENDING}; the transfer to the provider is #207.
 */
@Service
public class ApprovalService {

    private final BookingAccess access;
    private final BookingRepository bookings;
    private final QuoteRepository quotes;
    private final RoomInventoryRepository rooms;
    private final PaymentRepository payments;
    private final BookingStatusHistoryRepository history;
    private final TransactionTemplate tx;
    private final Clock clock;

    @SuppressWarnings("java:S107") // a Spring service's collaborators
    ApprovalService(BookingAccess access, BookingRepository bookings, QuoteRepository quotes,
                    RoomInventoryRepository rooms, PaymentRepository payments,
                    BookingStatusHistoryRepository history, TransactionTemplate tx, Clock clock) {
        this.access = access;
        this.bookings = bookings;
        this.quotes = quotes;
        this.rooms = rooms;
        this.payments = payments;
        this.history = history;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * Approves the provider's booking.
     *
     * @throws com.roomscanner.pp.common.error.ApiException {@code RESOURCE_NOT_FOUND} if there is no such booking
     *         or it is another provider's; {@code STATE_CONFLICT} unless it is {@code PENDING_APPROVAL}
     */
    public BookingDecisions.Outcome approve(UUID providerId, UUID bookingId) {
        String shard = access.shardOf(bookingId);
        return ShardContext.call(shard, () -> tx.execute(status -> {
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
            return access.outcome(booking, quote);
        }));
    }
}
