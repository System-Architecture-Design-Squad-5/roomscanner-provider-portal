package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.config.HoldProperties;
import com.roomscanner.pp.booking.domain.AppliedDiscount;
import com.roomscanner.pp.booking.domain.Quote;
import com.roomscanner.pp.booking.domain.QuoteStatus;
import com.roomscanner.pp.booking.domain.RoomInventory;
import com.roomscanner.pp.booking.domain.RoomNightInventory;
import com.roomscanner.pp.booking.integration.HoldExpiryKeys;
import com.roomscanner.pp.booking.repository.AppliedDiscountRepository;
import com.roomscanner.pp.booking.repository.BranchInfoRepository;
import com.roomscanner.pp.booking.repository.QuoteRepository;
import com.roomscanner.pp.booking.repository.RoomInventoryRepository;
import com.roomscanner.pp.booking.repository.RoomNightInventoryRepository;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.sharding.ShardContext;
import com.roomscanner.pp.common.types.PaymentMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Quote holds (PP-OP-05, D-05, D-14): places a quote's 15-minute hold on the room's nights, replaces the customer's
 * previous hold, replays a resent quote unchanged, and releases expired holds exactly once.
 *
 * <p><b>Locking.</b> Every change to a room's holds first locks that room's {@code room_inventory} row
 * ({@link RoomInventoryRepository#lockById}). Changes to one room then run one at a time, so the capacity check and
 * the update can't race, and nothing can deadlock on the night rows. Booking creation (#202) must take the same lock.
 *
 * <p><b>Exactly once.</b> A hold is released only by the caller whose {@link QuoteRepository#leaveActive} moved the
 * quote out of {@code ACTIVE}. Redis and the sweeper may both try; one wins, the other does nothing. A consumed quote
 * (its {@code PENDING_APPROVAL} booking) is never {@code ACTIVE}, so expiry never touches it.
 *
 * <p>Uses {@link TransactionTemplate}: the shard must be chosen before the transaction takes its connection.
 */
@Service
public class QuoteHoldService {

    /** PP-OP-05: {@code checkOutDate} at most 30 nights after {@code checkInDate}. */
    static final int MAX_NIGHTS = 30;

    private final RoomInventoryRepository rooms;
    private final BranchInfoRepository branches;
    private final QuoteRepository quotes;
    private final AppliedDiscountRepository discounts;
    private final RoomNightInventoryRepository nights;
    private final HoldExpiryKeys expiryKeys;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final HoldProperties properties;

    @SuppressWarnings("java:S107") // a Spring service's collaborators
    public QuoteHoldService(RoomInventoryRepository rooms, BranchInfoRepository branches, QuoteRepository quotes,
                            AppliedDiscountRepository discounts, RoomNightInventoryRepository nights,
                            HoldExpiryKeys expiryKeys, TransactionTemplate tx, Clock clock,
                            HoldProperties properties) {
        this.rooms = rooms;
        this.branches = branches;
        this.quotes = quotes;
        this.discounts = discounts;
        this.nights = nights;
        this.expiryKeys = expiryKeys;
        this.tx = tx;
        this.clock = clock;
        this.properties = properties;
    }

    /**
     * The quote ID for one request: the same source and idempotency key always give the same ID, so a resend finds
     * the quote it already placed instead of holding rooms again.
     */
    public static UUID quoteIdFor(String sourcePlatform, UUID idempotencyKey) {
        String name = "CREATE_QUOTE:" + sourcePlatform + ":" + idempotencyKey;
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Stores the quote and holds its rooms until {@code holdExpiresAt} (now + 15 min), in one transaction:
     * <ol>
     *   <li>A quote with this ID already exists: return it unchanged if the request matches ({@code replayed}),
     *       else 409 {@code IDEMPOTENCY_CONFLICT}. Nothing is held, released or extended.</li>
     *   <li>Release this room's holds whose 15 minutes are over, so they don't block this one.</li>
     *   <li>Release the customer's active hold on this room ({@code REPLACED}).</li>
     *   <li>Every night of the stay needs {@code quantity} free rooms, else 409 {@code INSUFFICIENT_AVAILABILITY}
     *       with {@code availableQuantity}. The whole transaction is rolled back, so the previous hold stays.</li>
     *   <li>Add the hold to every night and save the quote with its price.</li>
     * </ol>
     *
     * @throws ApiException 404 {@code RESOURCE_NOT_FOUND} for an unknown or archived room, 400
     *                      {@code VALIDATION_ERROR}, 409 as above
     */
    public QuoteHolds.Held placeHold(QuoteHolds.Place request) {
        validate(request);
        String shard = shardOfRoom(request.roomId());
        QuoteHolds.Held held = ShardContext.call(shard, () -> tx.execute(status -> placeInShard(request, shard)));
        if (!held.replayed()) {
            expiryKeys.schedule(shard, held.quoteId(), held.holdExpiresAt());
        }
        return held;
    }

    /**
     * Releases the quote's hold if it is still active and its 15 minutes are over. Safe to call any number of times
     * and from every instance: returns {@code true} only for the call that released it.
     */
    public boolean expire(String shard, UUID quoteId) {
        Boolean released = ShardContext.call(shard, () -> tx.execute(status -> {
            Optional<Quote> quote = quotes.findById(quoteId);
            if (quote.isEmpty() || quote.get().getStatus() != QuoteStatus.ACTIVE
                    || quote.get().getHoldExpiresAt().isAfter(clock.instant())) {
                return false;
            }
            rooms.lockById(quote.get().getRoomId());
            return release(quote.get(), QuoteStatus.EXPIRED);
        }));
        return Boolean.TRUE.equals(released);
    }

    /** IDs of active holds in this shard whose 15 minutes are over, oldest first, at most {@code limit}. */
    public List<UUID> overdueHolds(String shard, int limit) {
        return ShardContext.call(shard, () -> quotes.findOverdueQuoteIds(clock.instant(), PageRequest.of(0, limit)));
    }

    /**
     * D-05: rooms free on every night of {@code [checkIn, checkOut)}: total rooms minus the busiest night's
     * reservations and holds. Holds whose 15 minutes are over count until they are released (within one sweep).
     */
    public int availableQuantity(UUID roomId, LocalDate checkInDate, LocalDate checkOutDate) {
        List<ErrorDetail> problems = new ArrayList<>();
        checkDates(checkInDate, checkOutDate, problems);
        throwIfAny(problems);
        String shard = shardOfRoom(roomId);
        Integer available = ShardContext.call(shard, () -> tx.execute(status -> {
            RoomInventory room = rooms.findById(roomId).orElseThrow(() -> roomNotFound(roomId));
            return available(room, nights.findNights(roomId, checkInDate, checkOutDate));
        }));
        return Objects.requireNonNull(available);
    }

    private QuoteHolds.Held placeInShard(QuoteHolds.Place request, String shard) {
        RoomInventory room = rooms.lockById(request.roomId()).orElseThrow(() -> roomNotFound(request.roomId()));

        Optional<Quote> existing = quotes.findById(request.quoteId());
        if (existing.isPresent()) {
            return replay(existing.get(), request, room);
        }
        if (room.isArchived()) {
            throw roomNotFound(request.roomId());
        }

        Instant now = clock.instant();
        for (Quote overdue : quotes.findOverdueHolds(room.getRoomId(), now)) {
            release(overdue, QuoteStatus.EXPIRED);
        }
        quotes.findActiveHold(request.sourcePlatform(), request.customerId(), room.getRoomId())
                .ifPresent(previous -> release(previous, QuoteStatus.REPLACED));

        nights.createMissingNights(room.getRoomId(), CountryShards.countryOf(shard), request.checkInDate(),
                request.checkOutDate());
        int available = available(room, nights.findNights(room.getRoomId(), request.checkInDate(),
                request.checkOutDate()));
        if (available < request.quantity()) {
            throw new ApiException(BookingErrorCode.INSUFFICIENT_AVAILABILITY,
                    "Only " + available + " room(s) are free on every night of this stay.")
                    .with("availableQuantity", available);
        }
        nights.addHeld(room.getRoomId(), request.checkInDate(), request.checkOutDate(), request.quantity());

        QuoteHolds.Membership membership = request.membership();
        Quote quote = quotes.save(new Quote(request.quoteId(), request.customerId(), request.sourcePlatform(),
                room.getRoomId(), CountryShards.countryOf(shard), request.checkInDate(), request.checkOutDate(),
                request.quantity(), request.adults(), request.children(), request.paymentMode(), membership.tier(),
                membership.status(), membership.validUntil(), request.unitPricePerNight().amountMinor(),
                request.payeeAccountId(), now, now.plus(properties.ttl())));
        AppliedDiscount discount = null;
        if (request.discount() != null) {
            QuoteHolds.Discount d = request.discount();
            discount = discounts.save(new AppliedDiscount(quote.getQuoteId(), d.discountPackageId(), d.name(),
                    d.type(), d.value(), d.amount().amountMinor()));
        }
        return view(quote, discount, room, false);
    }

    /**
     * A resend of a request that already placed its quote. The contract compares the request, not the price: the
     * price may have changed since (D-06), and the original one stands.
     */
    private QuoteHolds.Held replay(Quote quote, QuoteHolds.Place request, RoomInventory room) {
        QuoteHolds.Membership membership = request.membership();
        boolean same = quote.getSourcePlatform().equals(request.sourcePlatform())
                && quote.getCustomerId().equals(request.customerId())
                && quote.getRoomId().equals(request.roomId())
                && quote.getCheckInDate().equals(request.checkInDate())
                && quote.getCheckOutDate().equals(request.checkOutDate())
                && quote.getQuantity() == request.quantity()
                && quote.getAdults() == request.adults()
                && quote.getChildren() == request.children()
                && quote.getPaymentMode() == request.paymentMode()
                && quote.getMembershipTier() == membership.tier()
                && quote.getMembershipStatus() == membership.status()
                && Objects.equals(quote.getMembershipValidUntil(), membership.validUntil());
        if (!same) {
            throw new ApiException(CommonErrorCode.IDEMPOTENCY_CONFLICT,
                    "This request ID was already used for a different quote.");
        }
        return view(quote, discounts.findById(quote.getQuoteId()).orElse(null), room, true);
    }

    /** The quote and its price. Call inside a transaction in the quote's shard. */
    QuoteHolds.Held describe(Quote quote, RoomInventory room) {
        return view(quote, discounts.findById(quote.getQuoteId()).orElse(null), room, false);
    }

    /** Releases the hold if this call is the one that moves the quote out of ACTIVE. */
    private boolean release(Quote quote, QuoteStatus to) {
        if (quotes.leaveActive(quote.getQuoteId(), to) == 0) {
            return false;
        }
        nights.addHeld(quote.getRoomId(), quote.getCheckInDate(), quote.getCheckOutDate(), -quote.getQuantity());
        return true;
    }

    private static int available(RoomInventory room, List<RoomNightInventory> stayNights) {
        int busiest = stayNights.stream().mapToInt(RoomNightInventory::takenQuantity).max().orElse(0);
        return Math.max(0, room.getTotalQuantity() - busiest);
    }

    /** The shard that holds booking's copy of this room. */
    private String shardOfRoom(UUID roomId) {
        for (String shard : CountryShards.SHARDS) {
            if (Boolean.TRUE.equals(ShardContext.call(shard, () -> rooms.existsById(roomId)))) {
                return shard;
            }
        }
        throw roomNotFound(roomId);
    }

    private QuoteHolds.Held view(Quote quote, AppliedDiscount discount, RoomInventory room, boolean replayed) {
        UUID providerId = branches.findById(room.getBranchId()).map(b -> b.getProviderId()).orElse(null);
        Money subtotal = Money.usd(quote.subtotalMinor());
        QuoteHolds.Discount applied = null;
        Money total = subtotal;
        if (discount != null) {
            Money amount = Money.usd(discount.getAmountMinor());
            applied = new QuoteHolds.Discount(discount.getDiscountPackageId(), discount.getName(),
                    discount.getType(), discount.getValue(), amount);
            total = subtotal.minus(amount);
        }
        return new QuoteHolds.Held(quote.getQuoteId(), quote.getRoomId(), room.getBranchId(), providerId,
                quote.getCountry(), quote.getCheckInDate(), quote.getCheckOutDate(), quote.getQuantity(),
                quote.getAdults(), quote.getChildren(), quote.getPaymentMode(), quote.nights(),
                Money.usd(quote.getUnitPricePerNightMinor()), subtotal, applied, total, quote.getPayeeAccountId(),
                quote.getHoldExpiresAt(), quote.getCreatedAt(), replayed);
    }

    private static void validate(QuoteHolds.Place r) {
        List<ErrorDetail> problems = new ArrayList<>();
        require(r.quoteId() != null, "quoteId", "is required", problems);
        require(r.sourcePlatform() != null && !r.sourcePlatform().isBlank(), "sourcePlatform", "is required",
                problems);
        require(r.customerId() != null && !r.customerId().isBlank(), "customerId", "is required", problems);
        require(r.roomId() != null, "roomId", "is required", problems);
        checkDates(r.checkInDate(), r.checkOutDate(), problems);
        require(r.quantity() >= 1, "quantity", "must be at least 1", problems);
        require(r.adults() >= 1, "adults", "must be at least 1", problems);
        require(r.children() >= 0, "children", "must not be negative", problems);
        require(r.paymentMode() != null, "paymentMode", "is required", problems);
        require(r.membership() != null && r.membership().tier() != null && r.membership().status() != null,
                "membership", "tier and status are required", problems);
        require(r.unitPricePerNight() != null && Money.USD.equals(r.unitPricePerNight().currency()),
                "unitPricePerNight", "must be in USD", problems);
        throwIfAny(problems);
        if (r.paymentMode() == PaymentMode.DIRECT) {
            throw BookingService.directNotAccepted();    // Ultimo: escrow replaces PayPal direct payments
        }

        if (r.discount() != null) {
            QuoteHolds.Discount d = r.discount();
            long subtotal = Math.multiplyExact(Math.multiplyExact(r.unitPricePerNight().amountMinor(),
                    ChronoUnit.DAYS.between(r.checkInDate(), r.checkOutDate())), r.quantity());
            require(d.discountPackageId() != null && d.name() != null && d.type() != null && d.value() >= 1,
                    "discount", "package ID, name, type and value are required", problems);
            require(d.amount() != null && Money.USD.equals(d.amount().currency())
                    && d.amount().amountMinor() <= subtotal, "discount.amount",
                    "must be in USD and not more than the subtotal", problems);
            throwIfAny(problems);
        }
    }

    private static void checkDates(LocalDate checkIn, LocalDate checkOut, List<ErrorDetail> problems) {
        if (checkIn == null || checkOut == null) {
            problems.add(new ErrorDetail("checkInDate", "check-in and check-out dates are required"));
            return;
        }
        long stayNights = ChronoUnit.DAYS.between(checkIn, checkOut);
        require(stayNights >= 1, "checkOutDate", "must be after checkInDate", problems);
        require(stayNights <= MAX_NIGHTS, "checkOutDate", "must be at most " + MAX_NIGHTS + " nights after checkInDate",
                problems);
    }

    private static void require(boolean ok, String field, String issue, List<ErrorDetail> problems) {
        if (!ok) {
            problems.add(new ErrorDetail(field, issue));
        }
    }

    private static void throwIfAny(List<ErrorDetail> problems) {
        if (!problems.isEmpty()) {
            throw new ApiException(CommonErrorCode.VALIDATION_ERROR, "Request validation failed.", problems);
        }
    }

    private static ApiException roomNotFound(UUID roomId) {
        return new ApiException(CommonErrorCode.RESOURCE_NOT_FOUND, "Room " + roomId + " was not found.");
    }
}
