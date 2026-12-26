package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.application.dto.BookingDecisions;
import com.roomscanner.pp.booking.domain.ActorType;
import com.roomscanner.pp.booking.domain.Booking;
import com.roomscanner.pp.booking.domain.BookingStatusHistory;
import com.roomscanner.pp.booking.domain.BranchInfo;
import com.roomscanner.pp.booking.domain.Payment;
import com.roomscanner.pp.booking.domain.Quote;
import com.roomscanner.pp.booking.domain.RoomInventory;
import com.roomscanner.pp.booking.repository.BookingRepository;
import com.roomscanner.pp.booking.repository.BookingStatusHistoryRepository;
import com.roomscanner.pp.booking.repository.PaymentRepository;
import com.roomscanner.pp.booking.repository.QuoteRepository;
import com.roomscanner.pp.booking.repository.RoomInventoryRepository;
import com.roomscanner.pp.booking.repository.RoomNightInventoryRepository;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import com.roomscanner.pp.common.sharding.ShardContext;
import com.roomscanner.pp.common.types.BookingStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CancellationService (T44): cancels a booking under D-08 and gives its rooms back at once.
 *
 * <table>
 *   <caption>D-08 cancellation rules ("today" is the branch's local date)</caption>
 *   <tr><th>Who</th><th>Allowed while</th></tr>
 *   <tr><td>Customer, through CP (PP-OP-09)</td><td>{@code PENDING_APPROVAL} or {@code CONFIRMED}, and today &lt;
 *       check-in</td></tr>
 *   <tr><td>Receptionist, through the PP frontend</td><td>{@code PENDING_APPROVAL} or {@code CONFIRMED}, and today
 *       &lt; checkout</td></tr>
 *   <tr><td>Anyone</td><td>never once {@code CANCELLED} or {@code COMPLETED}: 409 {@code STATE_CONFLICT}</td></tr>
 * </table>
 *
 * The booking is {@code CANCELLED} at once and real money's return is {@code PENDING}: the refund, payout or
 * transfer reversal and its retries are #243. {@code BOOKING_CANCELLED} is queued in the same transaction (#266).
 */
@Service
public class CancellationService {

    private static final int MAX_REASON = 500;

    private final BookingAccess access;
    private final BookingRepository bookings;
    private final QuoteRepository quotes;
    private final RoomInventoryRepository rooms;
    private final RoomNightInventoryRepository nights;
    private final PaymentRepository payments;
    private final BookingStatusHistoryRepository history;
    private final BookingOutbox outbox;
    private final TransactionTemplate tx;
    private final Clock clock;

    @SuppressWarnings("java:S107") // a Spring service's collaborators
    CancellationService(BookingAccess access, BookingRepository bookings, QuoteRepository quotes,
                        RoomInventoryRepository rooms, RoomNightInventoryRepository nights,
                        PaymentRepository payments, BookingStatusHistoryRepository history, BookingOutbox outbox,
                        TransactionTemplate tx, Clock clock) {
        this.access = access;
        this.bookings = bookings;
        this.quotes = quotes;
        this.rooms = rooms;
        this.nights = nights;
        this.payments = payments;
        this.history = history;
        this.outbox = outbox;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * The receptionist cancels one of their provider's bookings, until the day before checkout.
     *
     * @throws ApiException {@code RESOURCE_NOT_FOUND} (no such booking, or another provider's),
     *         {@code STATE_CONFLICT}, {@code CANCELLATION_WINDOW_CLOSED} or {@code VALIDATION_ERROR}
     */
    public BookingDecisions.Outcome cancelByReceptionist(UUID providerId, UUID bookingId, String reason) {
        validate(List.of(), reason);
        return cancel(bookingId, ActorType.RECEPTIONIST, reason, (target) -> {
            access.branchOwnedBy(providerId, target.room());
            return target.quote().getCheckOutDate();
        });
    }

    /**
     * The customer cancels their own booking through the CP that made it (PP-OP-09), until the day before
     * check-in. #205's {@code CANCEL_BOOKING} handler calls this after its idempotency check, so a resend with the
     * same key replays the first reply instead of reaching {@code STATE_CONFLICT}.
     *
     * @throws ApiException {@code RESOURCE_NOT_FOUND} (no such booking, or not this customer's),
     *         {@code STATE_CONFLICT}, {@code CANCELLATION_WINDOW_CLOSED} or {@code VALIDATION_ERROR}
     */
    public BookingDecisions.Outcome cancelByCustomer(BookingDecisions.CustomerCancel request) {
        List<ErrorDetail> problems = new ArrayList<>();
        if (request.bookingId() == null) {
            problems.add(new ErrorDetail("bookingId", "is required"));
        }
        if (request.customerId() == null || request.customerId().isBlank()) {
            problems.add(new ErrorDetail("customerId", "is required"));
        }
        if (request.sourcePlatform() == null || request.sourcePlatform().isBlank()) {
            problems.add(new ErrorDetail("sourcePlatform", "is required"));
        }
        validate(problems, request.reason());
        return cancel(request.bookingId(), ActorType.CUSTOMER, request.reason(), (target) -> {
            Quote quote = target.quote();
            if (!quote.getCustomerId().equals(request.customerId())
                    || !quote.getSourcePlatform().equals(request.sourcePlatform())) {
                throw BookingAccess.notFound();
            }
            return quote.getCheckInDate();
        });
    }

    /** The locked booking, its quote and its locked room, for the actor's check. */
    private record Target(Booking booking, Quote quote, RoomInventory room) {
    }

    /** Checks who is asking, then returns the first branch-local day on which they can no longer cancel. */
    private interface Authorize {
        LocalDate cutoff(Target target);
    }

    private BookingDecisions.Outcome cancel(UUID bookingId, ActorType actor, String reason, Authorize authorize) {
        String shard = access.shardOf(bookingId);
        return ShardContext.call(shard, () -> tx.execute(status -> {
            // Room first, then booking: the order quote holds and booking creation use for the room, so freeing
            // its nights can't deadlock with them, and the booking lock serialises cancel with approve.
            UUID roomId = bookings.findRoomIdOf(bookingId).orElseThrow(BookingAccess::notFound);
            RoomInventory room = rooms.lockById(roomId).orElseThrow(BookingAccess::notFound);
            Booking booking = bookings.lockById(bookingId).orElseThrow(BookingAccess::notFound);
            Quote quote = quotes.findById(booking.getQuoteId()).orElseThrow(BookingAccess::notFound);
            LocalDate cutoff = authorize.cutoff(new Target(booking, quote, room));   // before any state check

            if (!booking.isOpen()) {
                throw BookingAccess.stateConflict(booking, "cancelled");
            }
            BranchInfo branch = access.branchOf(room);
            LocalDate today = clock.instant().atZone(ZoneId.of(branch.getTimeZone())).toLocalDate();
            if (!today.isBefore(cutoff)) {
                throw new ApiException(BookingErrorCode.CANCELLATION_WINDOW_CLOSED,
                        (actor == ActorType.CUSTOMER ? "Customers can cancel until the day before check-in, "
                                : "Receptionists can cancel until the day before checkout, ")
                                + cutoff.minusDays(1) + ".")
                        .with("lastCancellationDate", cutoff.minusDays(1).toString());
            }

            Instant now = clock.instant();
            booking.cancel(now);
            Payment payment = payments.findById(quote.getQuoteId()).orElseThrow();
            payment.cancelled();
            history.save(new BookingStatusHistory(bookingId, BookingStatus.CANCELLED, actor, blankToNull(reason),
                    now));
            BookingDecisions.Outcome outcome = access.outcome(booking, quote);
            outbox.bookingCancelled(bookingId, null);
            // Last: this update flushes the changes above, then clears the persistence context.
            nights.releaseReserved(quote.getRoomId(), quote.getCheckInDate(), quote.getCheckOutDate(),
                    quote.getQuantity());
            return outcome;
        }));
    }

    private static void validate(List<ErrorDetail> problems, String reason) {
        List<ErrorDetail> all = new ArrayList<>(problems);
        if (reason != null && reason.length() > MAX_REASON) {
            all.add(new ErrorDetail("reason", "must be at most " + MAX_REASON + " characters"));
        }
        if (!all.isEmpty()) {
            throw new ApiException(CommonErrorCode.VALIDATION_ERROR, "Request validation failed.", all);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
