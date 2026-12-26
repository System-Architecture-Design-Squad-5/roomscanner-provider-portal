package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.application.dto.BookingEvents;
import com.roomscanner.pp.booking.application.dto.BookingWorkflow;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.domain.Booking;
import com.roomscanner.pp.booking.domain.BranchInfo;
import com.roomscanner.pp.booking.domain.OutboxEvent;
import com.roomscanner.pp.booking.domain.Payment;
import com.roomscanner.pp.booking.domain.Quote;
import com.roomscanner.pp.booking.domain.RoomInventory;
import com.roomscanner.pp.booking.repository.BookingRepository;
import com.roomscanner.pp.booking.repository.BookingStatusHistoryRepository;
import com.roomscanner.pp.booking.repository.BranchInfoRepository;
import com.roomscanner.pp.booking.repository.OutboxEventRepository;
import com.roomscanner.pp.booking.repository.PaymentRepository;
import com.roomscanner.pp.booking.repository.QuoteRepository;
import com.roomscanner.pp.booking.repository.RoomInventoryRepository;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeFactory;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.types.BookingStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Queues booking events in the transactional outbox (#266, PP-04 "Publishing"). Every method must run inside the
 * shard transaction that changed the booking, after taking the booking lock: the event commits or rolls back with
 * the change, and the lock keeps each booking's {@code sequence} in order. {@link OutboxRelay} publishes the rows.
 *
 * <p>Sequence numbers count a booking's changes: creation is 1, so CP's first event is 2 (as in the PP-04
 * examples). The CP and internal events of one change share its number.
 *
 * <p>For the payment tasks: #207 queues {@code ESCROW_RELEASE_UPDATED}, #243 {@code RETURN_PAYMENT_UPDATED} and
 * #289 {@code BOOKING_COMPLETED}, each with {@link #statusEvent}.
 */
@Component
public class BookingOutbox {

    private final OutboxEventRepository outbox;
    private final BookingRepository bookings;
    private final QuoteRepository quotes;
    private final RoomInventoryRepository rooms;
    private final BranchInfoRepository branches;
    private final PaymentRepository payments;
    private final BookingStatusHistoryRepository history;
    private final QuoteHoldService holds;
    private final EnvelopeFactory envelopes;
    private final EnvelopeJson json;
    private final Clock clock;

    @SuppressWarnings("java:S107") // a Spring component's collaborators
    BookingOutbox(OutboxEventRepository outbox, BookingRepository bookings, QuoteRepository quotes,
                  RoomInventoryRepository rooms, BranchInfoRepository branches, PaymentRepository payments,
                  BookingStatusHistoryRepository history, QuoteHoldService holds, EnvelopeFactory envelopes,
                  EnvelopeJson json, Clock clock) {
        this.outbox = outbox;
        this.bookings = bookings;
        this.quotes = quotes;
        this.rooms = rooms;
        this.branches = branches;
        this.payments = payments;
        this.history = history;
        this.holds = holds;
        this.envelopes = envelopes;
        this.json = json;
        this.clock = clock;
    }

    /** A new booking took rooms: internal event only (CP learns of it from the CREATE_BOOKING reply). */
    public void bookingCreated(UUID bookingId) {
        State state = load(bookingId);
        queueLifecycle(state, BookingEvents.BOOKING_CREATED, next(bookingId));
    }

    /** A booking was cancelled and gave its rooms back: {@code BOOKING_CANCELLED} for CP, and internally. */
    public void bookingCancelled(UUID bookingId, String message) {
        State state = load(bookingId);
        int sequence = next(bookingId);
        queueStatus(state, BookingEvents.BOOKING_CANCELLED, sequence, message);
        queueLifecycle(state, BookingEvents.BOOKING_CANCELLED, sequence);
    }

    /**
     * A PP-OP-11 event for CP with the booking's current state: {@code BOOKING_CONFIRMED},
     * {@code ESCROW_RELEASE_UPDATED}, {@code RETURN_PAYMENT_UPDATED} or {@code BOOKING_COMPLETED}.
     *
     * @param message optional short note shown to the customer
     */
    public void statusEvent(UUID bookingId, String eventType, String message) {
        queueStatus(load(bookingId), eventType, next(bookingId), message);
    }

    /** Whether this event type was already queued for the booking (e.g. its one {@code BOOKING_CONFIRMED}). */
    public boolean queued(UUID bookingId, String eventType) {
        return outbox.existsByBookingIdAndEventType(bookingId, eventType);
    }

    private int next(UUID bookingId) {
        return outbox.lastSequence(bookingId) + 1;
    }

    private void queueStatus(State s, String eventType, int sequence, String message) {
        boolean email = BookingEvents.BOOKING_CONFIRMED.equals(eventType)
                || BookingEvents.BOOKING_CANCELLED.equals(eventType);
        UUID eventId = UUID.randomUUID();
        BookingEvents.StatusEvent event = new BookingEvents.StatusEvent(eventId, eventType, clock.instant(),
                sequence, summary(s), email ? emailData(s) : null, message);
        save(eventId, BookingEvents.CP_TOPIC, eventType, s.booking().getBookingId(), sequence, event);
    }

    private void queueLifecycle(State s, String eventType, int sequence) {
        BookingEvents.Lifecycle event = new BookingEvents.Lifecycle(s.booking().getBookingId(), eventType, sequence,
                clock.instant(), s.branch().getProviderId(), s.branch().getBranchId(), s.room().getRoomId(),
                s.quote().getCountry(), s.branch().getCity(), s.quote().getCheckInDate(),
                s.quote().getCheckOutDate(), s.quote().getQuantity());
        save(UUID.randomUUID(), BookingEvents.INTERNAL_TOPIC, eventType, s.booking().getBookingId(), sequence,
                event);
    }

    private void save(UUID eventId, String topic, String eventType, UUID bookingId, int sequence, Object payload) {
        // correlationId is the bookingId: it groups every event of one booking (PP-04 "Kafka envelope")
        Envelope<Object> envelope = envelopes.event(eventType, bookingId, null, payload);
        Instant now = clock.instant();
        outbox.save(new OutboxEvent(eventId, topic, bookingId.toString(), eventType, bookingId, sequence,
                json.write(envelope), now));
    }

    private BookingEvents.Summary summary(State s) {
        Booking booking = s.booking();
        Quote quote = s.quote();
        Payment payment = s.payment();
        QuoteHolds.Held price = s.price();
        return new BookingEvents.Summary(booking.getBookingId(), booking.getBookingCode(), booking.getStatus(),
                quote.getCustomerId(), s.branch().getProviderId(), s.branch().getBranchId(), s.room().getRoomId(),
                null, s.branch().getBranchName(), s.room().getRoomName(), quote.getCheckInDate(),
                quote.getCheckOutDate(), quote.getQuantity(), quote.getAdults(), quote.getChildren(),
                new BookingWorkflow.PriceBreakdown(price.nights(), price.quantity(), price.unitPricePerNight(),
                        price.subtotal(), price.discount(), price.total()),
                new BookingEvents.PaymentStatus(quote.getPaymentMode(), payment.getOrderId(),
                        payment.getPaymentReference(), payment.getEscrowStatus(), payment.getReleaseReference(),
                        payment.getReturnPaymentStatus()),
                booking.getStatus() != BookingStatus.CANCELLED ? null
                        : history.findFirstByBookingIdAndToStatusOrderByChangedAtDesc(booking.getBookingId(),
                                BookingStatus.CANCELLED).map(BookingAccess::cancellation).orElse(null),
                booking.getCreatedAt(), booking.getUpdatedAt());
    }

    private BookingEvents.EmailData emailData(State s) {
        BranchInfo branch = s.branch();
        Quote quote = s.quote();
        return new BookingEvents.EmailData(s.booking().getBookingCode(), null, branch.getBranchName(),
                branch.getAddressLine() + ", " + branch.getCity() + ", " + branch.getCountry(),
                branch.getBranchPhone(), s.room().getRoomName(), quote.getCheckInDate(), quote.getCheckOutDate(),
                branch.getCheckInTime(), quote.getQuantity(), quote.getAdults(), quote.getChildren(),
                s.price().total());
    }

    private record State(Booking booking, Quote quote, RoomInventory room, BranchInfo branch, Payment payment,
                         QuoteHolds.Held price) {
    }

    private State load(UUID bookingId) {
        Booking booking = bookings.findById(bookingId).orElseThrow();
        Quote quote = quotes.findById(booking.getQuoteId()).orElseThrow();
        RoomInventory room = rooms.findById(quote.getRoomId()).orElseThrow();
        BranchInfo branch = branches.findById(room.getBranchId()).orElseThrow();
        Payment payment = payments.findById(quote.getQuoteId()).orElseThrow();
        return new State(booking, quote, room, branch, payment, holds.describe(quote, room));
    }
}
