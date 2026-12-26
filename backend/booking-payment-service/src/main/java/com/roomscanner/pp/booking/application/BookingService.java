package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.application.dto.BookingCommands;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.domain.ActorType;
import com.roomscanner.pp.booking.domain.Booking;
import com.roomscanner.pp.booking.domain.BookingStatusHistory;
import com.roomscanner.pp.booking.domain.BranchInfo;
import com.roomscanner.pp.booking.domain.CustomerBookingIndex;
import com.roomscanner.pp.booking.domain.Payment;
import com.roomscanner.pp.booking.domain.PaymentBinding;
import com.roomscanner.pp.booking.domain.Quote;
import com.roomscanner.pp.booking.domain.QuoteStatus;
import com.roomscanner.pp.booking.domain.RoomInventory;
import com.roomscanner.pp.booking.repository.BookingRepository;
import com.roomscanner.pp.booking.repository.BookingStatusHistoryRepository;
import com.roomscanner.pp.booking.repository.BranchInfoRepository;
import com.roomscanner.pp.booking.repository.CustomerBookingIndexRepository;
import com.roomscanner.pp.booking.repository.PaymentBindingRepository;
import com.roomscanner.pp.booking.repository.PaymentRepository;
import com.roomscanner.pp.booking.repository.QuoteRepository;
import com.roomscanner.pp.booking.repository.RoomInventoryRepository;
import com.roomscanner.pp.booking.repository.RoomNightInventoryRepository;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.sharding.ShardContext;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.PaymentGateway;
import com.roomscanner.pp.common.types.PaymentMode;
import com.roomscanner.pp.common.types.PaymentState;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * PP-OP-06 CreateBooking (#202): turns a quote's hold into a {@code PENDING_APPROVAL} booking, in one transaction
 * in the quote's country shard. A booking that fails any check reserves nothing.
 *
 * <p>Order of checks (PP-03 "PP validation order"; the Kafka handler #205 runs steps 1-3, #214 step 6 and #206 the
 * gateway part of step 7):
 * <ol>
 *   <li>Input: required fields, the payment-mode combinations, and rooms ≤ guests (422
 *       {@code BOOKING_QUANTITY_EXCEEDS_GUESTS}).</li>
 *   <li>Lock the room, the same lock {@link QuoteHoldService} takes, so the hold can't expire or be replaced
 *       meanwhile.</li>
 *   <li>Bindings, before expiry (step 4): the quote's booking already exists → return it if this is the same
 *       request, else {@code QUOTE_ALREADY_CONSUMED}. The order or payment paid for another quote →
 *       {@code ORDER_ALREADY_BOUND} / {@code PAYMENT_ALREADY_BOUND}.</li>
 *   <li>Quote (step 5): occupancy, same customer, room, dates, guests and payment mode ({@code QUOTE_MISMATCH}),
 *       and an active hold ({@code QUOTE_EXPIRED}).</li>
 *   <li>The payment is the quote's total, amount and currency ({@code PAYMENT_AMOUNT_MISMATCH}).</li>
 *   <li>Consume the quote, move its rooms from held to reserved, and save the booking, payment, bindings and the
 *       customer index (step 8).</li>
 * </ol>
 * A {@code PENDING_APPROVAL} booking never expires: the hold sweeper only touches {@code ACTIVE} quotes.
 */
@Service
public class BookingService {

    private static final Pattern E164 = Pattern.compile("\\+[1-9]\\d{6,14}");
    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");
    private static final String CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"; // no 0/O, 1/I
    private static final int MAX_SPECIAL_REQUEST = 500;

    private final QuoteHoldService holds;
    private final QuoteRepository quotes;
    private final RoomInventoryRepository rooms;
    private final RoomNightInventoryRepository nights;
    private final BranchInfoRepository branches;
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final PaymentBindingRepository bindings;
    private final CustomerBookingIndexRepository customerIndex;
    private final BookingStatusHistoryRepository history;
    private final BookingOutbox outbox;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    @SuppressWarnings("java:S107") // a Spring service's collaborators
    public BookingService(QuoteHoldService holds, QuoteRepository quotes, RoomInventoryRepository rooms,
                          RoomNightInventoryRepository nights, BranchInfoRepository branches,
                          BookingRepository bookings, PaymentRepository payments, PaymentBindingRepository bindings,
                          CustomerBookingIndexRepository customerIndex, BookingStatusHistoryRepository history,
                          BookingOutbox outbox, TransactionTemplate tx, Clock clock) {
        this.holds = holds;
        this.quotes = quotes;
        this.rooms = rooms;
        this.nights = nights;
        this.branches = branches;
        this.bookings = bookings;
        this.payments = payments;
        this.bindings = bindings;
        this.customerIndex = customerIndex;
        this.history = history;
        this.outbox = outbox;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * Creates the booking, or returns the one this request already created ({@code replayed}).
     *
     * @throws ApiException with a {@link BookingErrorCode} or {@code VALIDATION_ERROR}; nothing is reserved
     */
    public BookingCommands.Created createBooking(BookingCommands.Create request) {
        validate(request);
        String shard = shardOfQuote(request.quoteId());
        try {
            return ShardContext.call(shard, () -> tx.execute(status -> createInShard(request, shard)));
        } catch (DataIntegrityViolationException e) {
            // Two requests raced to bind the same order or payment from different shards; the loser's insert hit
            // the binding's primary key. Report what the winner bound.
            throw ShardContext.call(shard, () -> tx.execute(status -> bindingConflict(request)
                    .orElseThrow(() -> e)));
        }
    }

    private BookingCommands.Created createInShard(BookingCommands.Create request, String shard) {
        UUID roomId = quotes.findRoomIdOf(request.quoteId()).orElseThrow(BookingService::noSuchQuote);
        RoomInventory room = rooms.lockById(roomId).orElseThrow(BookingService::noSuchQuote);
        Quote quote = quotes.findById(request.quoteId()).orElseThrow(BookingService::noSuchQuote);  // read after the lock

        Optional<Booking> existing = bookings.findByQuoteId(quote.getQuoteId());
        if (existing.isPresent()) {
            return replay(existing.get(), quote, room, request);
        }
        bindingConflict(request).ifPresent(conflict -> {
            throw conflict;
        });

        checkAgainstQuote(request, quote, room);
        QuoteHolds.Held price = holds.describe(quote, room);
        Money paid = request.payment().amount();
        if (!price.total().equals(paid)) {
            throw new ApiException(BookingErrorCode.PAYMENT_AMOUNT_MISMATCH,
                    "The payment must be the quote's total, " + price.total().amountMinor() + " "
                            + price.total().currency() + ".");
        }

        if (quotes.leaveActive(quote.getQuoteId(), QuoteStatus.CONSUMED) == 0) {
            throw quoteExpired();   // can't happen under the room lock, but never reserve without the hold
        }
        nights.moveHeldToReserved(quote.getRoomId(), quote.getCheckInDate(), quote.getCheckOutDate(),
                quote.getQuantity());

        Instant now = clock.instant();
        BookingCommands.Customer customer = request.customer();
        QuoteHolds.Membership membership = request.membership();
        BookingCommands.Payment payment = request.payment();
        Booking booking = bookings.save(Booking.pendingApproval(UUID.randomUUID(), newBookingCode(quote.getCountry()),
                quote.getQuoteId(), quote.getCountry(), customer.email(), customer.phone(),
                customer.countryOfResidence(), membership.tier(), membership.status(), membership.validUntil(),
                blankToNull(request.specialRequest()), now));
        history.save(new BookingStatusHistory(booking.getBookingId(), BookingStatus.PENDING_APPROVAL,
                ActorType.CUSTOMER, null, now));
        payments.save(Payment.received(quote.getQuoteId(), quote.getCountry(), payment.gateway(), payment.orderId(),
                payment.paymentReference(), payment.chargeReference(), paid.amountMinor(), payment.paidAt(),
                payment.mode() == PaymentMode.ESCROW));
        for (Map.Entry<PaymentBinding.Type, String> value : bindingValues(request).entrySet()) {
            bindings.save(new PaymentBinding(value.getKey(), value.getValue(), quote.getQuoteId(),
                    quote.getCountry(), now));
        }
        customerIndex.save(new CustomerBookingIndex(quote.getCustomerId(), booking.getBookingId(),
                quote.getCountry()));
        outbox.bookingCreated(booking.getBookingId());   // internal only: CP learns of it from the reply
        bookings.flush();   // surface a binding conflict here, inside createBooking's catch
        return created(booking, quote, room, price, payment, false);
    }

    /**
     * The quote already has a booking. Same request (same customer, order and payment): return the booking as it
     * is. Anything else: the quote is used up.
     */
    private BookingCommands.Created replay(Booking booking, Quote quote, RoomInventory room,
                                           BookingCommands.Create request) {
        Payment payment = payments.findById(quote.getQuoteId()).orElseThrow();
        BookingCommands.Payment sent = request.payment();
        boolean same = quote.getCustomerId().equals(request.customer().customerId())
                && booking.getCustomerEmail().equals(request.customer().email())
                && payment.getOrderId().equals(sent.orderId())
                && Objects.equals(payment.getPaymentReference(), sent.paymentReference())
                && Objects.equals(payment.getChargeReference(), sent.chargeReference())
                && payment.getAmountMinor() == sent.amount().amountMinor();
        if (!same) {
            throw new ApiException(BookingErrorCode.QUOTE_ALREADY_CONSUMED,
                    "This quote has already been booked. Request a new quote.");
        }
        return created(booking, quote, room, holds.describe(quote, room), sent, true);
    }

    /** The first binding of this request's order, payment or charge that belongs to a different quote. */
    private Optional<ApiException> bindingConflict(BookingCommands.Create request) {
        for (Map.Entry<PaymentBinding.Type, String> value : bindingValues(request).entrySet()) {
            Optional<PaymentBinding> bound = bindings.findById(new PaymentBinding.Key(value.getKey(),
                    value.getValue()));
            if (bound.isPresent() && !bound.get().getQuoteId().equals(request.quoteId())) {
                return Optional.of(value.getKey() == PaymentBinding.Type.ORDER
                        ? new ApiException(BookingErrorCode.ORDER_ALREADY_BOUND,
                                "This order has already paid for another booking.")
                        : new ApiException(BookingErrorCode.PAYMENT_ALREADY_BOUND,
                                "This payment has already paid for another booking."));
            }
        }
        return Optional.empty();
    }

    private void checkAgainstQuote(BookingCommands.Create request, Quote quote, RoomInventory room) {
        if (request.adults() + request.children() > request.quantity() * room.getMaxOccupancy()) {
            throw new ApiException(BookingErrorCode.OCCUPANCY_EXCEEDED,
                    request.quantity() + " room(s) fit at most " + request.quantity() * room.getMaxOccupancy()
                            + " guests.");
        }
        boolean matches = quote.getCustomerId().equals(request.customer().customerId())
                && quote.getRoomId().equals(request.roomId())
                && quote.getCheckInDate().equals(request.checkInDate())
                && quote.getCheckOutDate().equals(request.checkOutDate())
                && quote.getQuantity() == request.quantity()
                && quote.getAdults() == request.adults()
                && quote.getChildren() == request.children()
                && quote.getPaymentMode() == request.payment().mode();
        if (!matches) {
            throw new ApiException(BookingErrorCode.QUOTE_MISMATCH,
                    "The booking doesn't match its quote (customer, room, dates, guests or payment mode).");
        }
        if (quote.getStatus() != QuoteStatus.ACTIVE || !quote.getHoldExpiresAt().isAfter(clock.instant())) {
            throw quoteExpired();
        }
    }

    /** ORDER is scoped by who sent it; PAYMENT and CHARGE by the gateway. */
    private static Map<PaymentBinding.Type, String> bindingValues(BookingCommands.Create request) {
        BookingCommands.Payment payment = request.payment();
        Map<PaymentBinding.Type, String> values = new EnumMap<>(PaymentBinding.Type.class);
        values.put(PaymentBinding.Type.ORDER, request.sourcePlatform() + ":" + payment.orderId());
        if (payment.paymentReference() != null) {
            values.put(PaymentBinding.Type.PAYMENT, payment.gateway() + ":" + payment.paymentReference());
        }
        if (payment.chargeReference() != null) {
            values.put(PaymentBinding.Type.CHARGE, payment.gateway() + ":" + payment.chargeReference());
        }
        return values;
    }

    private BookingCommands.Created created(Booking booking, Quote quote, RoomInventory room, QuoteHolds.Held price,
                                            BookingCommands.Payment payment, boolean replayed) {
        Optional<BranchInfo> branch = branches.findById(room.getBranchId());
        return new BookingCommands.Created(booking.getBookingId(), booking.getBookingCode(), booking.getStatus(),
                quote.getCustomerId(), branch.map(BranchInfo::getProviderId).orElse(null), room.getBranchId(),
                room.getRoomId(), branch.map(BranchInfo::getBranchName).orElse(null),
                branch.map(BranchInfo::getBranchPhone).orElse(null), room.getRoomName(), quote.getCheckInDate(),
                quote.getCheckOutDate(), quote.getQuantity(), quote.getAdults(), quote.getChildren(), price,
                quote.getPaymentMode(), payment.orderId(), payment.paymentReference(), quote.getCheckInDate(),
                booking.getCreatedAt(), booking.getUpdatedAt(), replayed);
    }

    /** {@code RS-VN-24F7Q}: country plus 5 characters that can't be misread. */
    private String newBookingCode(String country) {
        while (true) {
            StringBuilder code = new StringBuilder("RS-").append(country).append('-');
            for (int i = 0; i < 5; i++) {
                code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
            }
            if (!bookings.existsByBookingCode(code.toString())) {
                return code.toString();
            }
        }
    }

    /** The shard that holds the quote. */
    private String shardOfQuote(UUID quoteId) {
        for (String shard : CountryShards.SHARDS) {
            if (Boolean.TRUE.equals(ShardContext.call(shard, () -> quotes.existsById(quoteId)))) {
                return shard;
            }
        }
        throw noSuchQuote();
    }

    private static void validate(BookingCommands.Create r) {
        List<ErrorDetail> problems = new ArrayList<>();
        require(r.sourcePlatform() != null && !r.sourcePlatform().isBlank(), "sourcePlatform", "is required",
                problems);
        require(r.quoteId() != null, "quoteId", "is required", problems);
        require(r.roomId() != null, "roomId", "is required", problems);
        require(r.checkInDate() != null && r.checkOutDate() != null, "checkInDate",
                "check-in and check-out dates are required", problems);
        require(r.quantity() >= 1, "quantity", "must be at least 1", problems);
        require(r.adults() >= 1, "adults", "must be at least 1", problems);
        require(r.children() >= 0, "children", "must not be negative", problems);
        require(r.specialRequest() == null || r.specialRequest().length() <= MAX_SPECIAL_REQUEST, "specialRequest",
                "must be at most " + MAX_SPECIAL_REQUEST + " characters", problems);
        require(r.membership() != null && r.membership().tier() != null && r.membership().status() != null,
                "membership", "tier and status are required", problems);

        BookingCommands.Customer c = r.customer();
        if (c == null) {
            problems.add(new ErrorDetail("customer", "is required"));
        } else {
            require(notBlank(c.customerId()), "customer.customerId", "is required", problems);
            require(notBlank(c.email()) && c.email().length() <= 254 && c.email().contains("@"), "customer.email",
                    "must be an email address", problems);
            require(c.phone() != null && E164.matcher(c.phone()).matches(), "customer.phone",
                    "must be an E.164 number, e.g. +84901234567", problems);
            require(c.countryOfResidence() != null && COUNTRY.matcher(c.countryOfResidence()).matches(),
                    "customer.countryOfResidence", "must be an ISO alpha-2 code", problems);
        }
        checkPayment(r.payment(), problems);
        if (!problems.isEmpty()) {
            throw new ApiException(CommonErrorCode.VALIDATION_ERROR, "Request validation failed.", problems);
        }
        if (r.payment().mode() == PaymentMode.DIRECT) {
            throw directNotAccepted();
        }
        if (r.quantity() > r.adults() + r.children()) {
            throw new ApiException(BookingErrorCode.BOOKING_QUANTITY_EXCEEDS_GUESTS,
                    "Each room needs at least one guest: " + r.quantity() + " rooms for "
                            + (r.adults() + r.children()) + " guests.");
        }
    }

    /** The schema's payment-mode combinations (02-shared-types PaymentInfo). */
    private static void checkPayment(BookingCommands.Payment p, List<ErrorDetail> problems) {
        if (p == null) {
            problems.add(new ErrorDetail("payment", "is required"));
            return;
        }
        require(p.mode() != null && p.gateway() != null && p.state() != null, "payment",
                "mode, gateway and state are required", problems);
        require(notBlank(p.orderId()) && p.orderId().length() <= 120, "payment.orderId", "is required", problems);
        require(p.amount() != null, "payment.amount", "is required", problems);
        if (p.mode() == null) {
            return;
        }
        boolean combination = switch (p.mode()) {
            case SIMULATED -> p.gateway() == PaymentGateway.NONE && p.state() == PaymentState.SIMULATED_ISSUED
                    && p.paymentReference() == null && p.chargeReference() == null && p.paidAt() == null;
            case DIRECT -> p.gateway() == PaymentGateway.PAYPAL_SANDBOX && p.state() == PaymentState.CAPTURED
                    && notBlank(p.paymentReference()) && p.paidAt() != null;
            case ESCROW -> p.gateway() == PaymentGateway.STRIPE_SANDBOX && p.state() == PaymentState.CAPTURED_HELD
                    && notBlank(p.paymentReference()) && notBlank(p.chargeReference()) && p.paidAt() != null;
        };
        require(combination, "payment", "gateway, state, references and paidAt don't fit mode " + p.mode(),
                problems);
    }

    private static void require(boolean ok, String field, String issue, List<ErrorDetail> problems) {
        if (!ok) {
            problems.add(new ErrorDetail(field, issue));
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static String blankToNull(String value) {
        return notBlank(value) ? value : null;
    }

    /**
     * PayPal {@code DIRECT} stays in the contract's schema for Medium compatibility (D-07), but this portal is at
     * Ultimo, where escrow replaces direct payments (SRS 2.6.3). Nothing here could verify a PayPal capture, so no
     * rooms are reserved on one.
     */
    static ApiException directNotAccepted() {
        return new ApiException(CommonErrorCode.BUSINESS_RULE_VIOLATION,
                "This Provider Portal accepts ESCROW payments only; DIRECT (PayPal) isn't supported.");
    }

    private static ApiException noSuchQuote() {
        return new ApiException(BookingErrorCode.QUOTE_MISMATCH, "There is no such quote. Request a new quote.");
    }

    private static ApiException quoteExpired() {
        return new ApiException(BookingErrorCode.QUOTE_EXPIRED,
                "The price quote is no longer valid. Request a new quote.");
    }
}
