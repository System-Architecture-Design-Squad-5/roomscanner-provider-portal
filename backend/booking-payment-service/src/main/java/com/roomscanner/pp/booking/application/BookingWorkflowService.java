package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.application.dto.BookingDecisions;
import com.roomscanner.pp.booking.application.dto.BookingWorkflow;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.domain.Booking;
import com.roomscanner.pp.booking.domain.BookingStatusHistory;
import com.roomscanner.pp.booking.domain.BranchInfo;
import com.roomscanner.pp.booking.domain.Payment;
import com.roomscanner.pp.booking.domain.Quote;
import com.roomscanner.pp.booking.domain.RoomInventory;
import com.roomscanner.pp.booking.repository.BookingRepository;
import com.roomscanner.pp.booking.repository.BookingStatusHistoryRepository;
import com.roomscanner.pp.booking.repository.BookingWorkflowQueries;
import com.roomscanner.pp.booking.repository.BookingWorkflowRow;
import com.roomscanner.pp.booking.repository.PaymentRepository;
import com.roomscanner.pp.booking.repository.QuoteRepository;
import com.roomscanner.pp.booking.repository.RoomInventoryRepository;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import com.roomscanner.pp.common.sharding.ShardContext;
import com.roomscanner.pp.common.types.BookingStatus;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The receptionist's booking workflow (T44 "Receptionist API: workflow lists, details, archive"; PP-ROOM-M02).
 *
 * <ul>
 *   <li><b>Lists (#198):</b> one tab per status plus the archived view, the provider's bookings only, newest first,
 *       so new pending requests are on top. A provider's bookings can be in both country shards: each shard is
 *       read in the same order and the pages are merged, and the cursor is the last row's position, so paging
 *       neither skips nor repeats a booking.</li>
 *   <li><b>Detail (#198):</b> one booking with its guest, stay, price breakdown, payment and history.</li>
 *   <li><b>Archive (#265):</b> moves finished bookings ({@code CANCELLED}, {@code COMPLETED}) out of the active
 *       tabs into the archived view. Only that flag changes: the booking, its payment, its inventory and what CP
 *       sees stay the same. Archiving is not cancellation.</li>
 * </ul>
 *
 * Reads run in read-only transactions and change nothing.
 */
@Service
public class BookingWorkflowService {

    static final int DEFAULT_LIMIT = 10;
    static final int MAX_LIMIT = 50;
    private static final Comparator<BookingWorkflow.Row> NEWEST_FIRST = Comparator
            .comparing(BookingWorkflow.Row::createdAt)
            // PostgreSQL orders uuids by their bytes, which is the order of their lowercase hex strings
            .thenComparing(row -> row.bookingId().toString())
            .reversed();

    private final BookingAccess access;
    private final BookingRepository bookings;
    private final QuoteRepository quotes;
    private final RoomInventoryRepository rooms;
    private final PaymentRepository payments;
    private final BookingStatusHistoryRepository history;
    private final QuoteHoldService holds;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;

    @SuppressWarnings("java:S107") // a Spring service's collaborators
    BookingWorkflowService(BookingAccess access, BookingRepository bookings, QuoteRepository quotes,
                           RoomInventoryRepository rooms, PaymentRepository payments,
                           BookingStatusHistoryRepository history, QuoteHoldService holds, TransactionTemplate tx) {
        this.access = access;
        this.bookings = bookings;
        this.quotes = quotes;
        this.rooms = rooms;
        this.payments = payments;
        this.history = history;
        this.holds = holds;
        this.tx = tx;
        this.readTx = new TransactionTemplate(Objects.requireNonNull(tx.getTransactionManager()));
        this.readTx.setReadOnly(true);
    }

    /**
     * One page of a tab, newest first.
     *
     * @param branchId only this branch's bookings, or all the provider's if null
     * @param limit    1 to 50, default 10
     * @param cursor   {@code pageInfo.nextCursor} of the previous page, or null for the first page
     * @throws ApiException {@code VALIDATION_ERROR} for a bad limit, {@code INVALID_CURSOR} for a cursor that isn't
     *         from this tab and branch
     */
    public BookingWorkflow.Page list(UUID providerId, BookingWorkflow.Tab tab, UUID branchId, Integer limit,
                                     String cursor) {
        BookingWorkflow.Tab shown = tab == null ? BookingWorkflow.Tab.PENDING_APPROVAL : tab;
        int size = limit == null ? DEFAULT_LIMIT : limit;
        if (size < 1 || size > MAX_LIMIT) {
            throw new ApiException(CommonErrorCode.VALIDATION_ERROR, "Request validation failed.",
                    List.of(new ErrorDetail("limit", "must be between 1 and " + MAX_LIMIT)));
        }
        Cursor after = cursor == null || cursor.isBlank() ? null : Cursor.decode(cursor, shown, branchId);

        List<BookingWorkflow.Row> rows = new ArrayList<>();
        for (String shard : CountryShards.SHARDS) {
            rows.addAll(ShardContext.call(shard, () -> readTx.execute(status -> bookings
                    .findWorkflowPage(providerId, branchId, shown == BookingWorkflow.Tab.ARCHIVED, shown.status(),
                            after == null ? null : after.createdAt(), after == null ? null : after.bookingId(),
                            size + 1)
                    .stream().map(BookingWorkflowService::row).toList())));
        }
        rows.sort(NEWEST_FIRST);
        boolean hasMore = rows.size() > size;
        List<BookingWorkflow.Row> page = hasMore ? rows.subList(0, size) : rows;
        BookingWorkflow.Row last = page.isEmpty() ? null : page.get(page.size() - 1);
        String next = hasMore ? new Cursor(shown, branchId, last.createdAt(), last.bookingId()).encode() : null;
        return new BookingWorkflow.Page(List.copyOf(page), new BookingWorkflow.PageInfo(size, next, hasMore));
    }

    /** How many bookings each tab holds, across both shards. */
    public BookingWorkflow.Counts counts(UUID providerId, UUID branchId) {
        Map<BookingWorkflow.Tab, Long> tabs = new EnumMap<>(BookingWorkflow.Tab.class);
        for (BookingWorkflow.Tab tab : BookingWorkflow.Tab.values()) {
            tabs.put(tab, 0L);
        }
        for (String shard : CountryShards.SHARDS) {
            ShardContext.run(shard, () -> readTx.executeWithoutResult(status -> {
                bookings.countActiveByStatus(providerId, branchId).forEach((bookingStatus, count) ->
                        tabs.merge(BookingWorkflow.Tab.valueOf(bookingStatus.name()), count, Long::sum));
                tabs.merge(BookingWorkflow.Tab.ARCHIVED, bookings.countArchived(providerId, branchId), Long::sum);
            }));
        }
        return new BookingWorkflow.Counts(tabs);
    }

    /**
     * One of the provider's bookings in full.
     *
     * @throws ApiException {@code RESOURCE_NOT_FOUND} if there is no such booking or it is another provider's
     */
    public BookingWorkflow.Detail detail(UUID providerId, UUID bookingId) {
        String shard = access.shardOf(bookingId);
        return ShardContext.call(shard, () -> readTx.execute(status -> {
            Booking booking = bookings.findById(bookingId).orElseThrow(BookingAccess::notFound);
            Quote quote = quotes.findById(booking.getQuoteId()).orElseThrow(BookingAccess::notFound);
            RoomInventory room = rooms.findById(quote.getRoomId()).orElseThrow(BookingAccess::notFound);
            BranchInfo branch = access.branchOwnedBy(providerId, room);
            Payment payment = payments.findById(quote.getQuoteId()).orElseThrow();
            List<BookingStatusHistory> changes = history.findByBookingIdOrderByChangedAtAsc(bookingId);
            QuoteHolds.Held price = holds.describe(quote, room);

            BookingDecisions.Cancellation cancellation = booking.getStatus() != BookingStatus.CANCELLED ? null
                    : changes.stream().filter(change -> change.getToStatus() == BookingStatus.CANCELLED)
                            .reduce((first, second) -> second).map(BookingAccess::cancellation).orElse(null);
            return new BookingWorkflow.Detail(booking.getBookingId(), booking.getBookingCode(), booking.getStatus(),
                    booking.isArchivedFromWorkflow(), quote.getCustomerId(),
                    new BookingWorkflow.Guest(booking.getCustomerEmail(), booking.getCustomerPhone(),
                            booking.getCustomerCountry()),
                    new BookingWorkflow.Membership(booking.getMembershipTier(), booking.getMembershipStatus(),
                            booking.getMembershipValidUntil()),
                    branch.getBranchId(), branch.getBranchName(), room.getRoomId(), room.getRoomName(),
                    quote.getCheckInDate(), quote.getCheckOutDate(), quote.getQuantity(), quote.getAdults(),
                    quote.getChildren(), booking.getSpecialRequest(),
                    new BookingWorkflow.PriceBreakdown(price.nights(), price.quantity(), price.unitPricePerNight(),
                            price.subtotal(), price.discount(), price.total()),
                    BookingAccess.paymentStatus(quote, payment), cancellation,
                    changes.stream().map(change -> new BookingWorkflow.StatusChange(change.getToStatus(),
                            change.getActor(), change.getReason(), change.getChangedAt())).toList(),
                    booking.getCreatedAt(), booking.getUpdatedAt());
        }));
    }

    /**
     * Archives the selection, all or nothing: every booking must be the provider's and finished. Archiving an
     * already archived booking again changes nothing, so a repeated request is harmless.
     *
     * @throws ApiException {@code RESOURCE_NOT_FOUND} (with the IDs) if any booking is unknown or another
     *         provider's; {@code STATE_CONFLICT} (with the IDs) if any is still pending or confirmed
     */
    public BookingWorkflow.ArchiveResult archive(UUID providerId, BookingWorkflow.ArchiveRequest request) {
        Set<UUID> selected = new LinkedHashSet<>(request.bookingIds());
        Map<String, List<UUID>> byShard = new LinkedHashMap<>();
        List<BookingWorkflowQueries.OwnedBooking> owned = new ArrayList<>();
        for (String shard : CountryShards.SHARDS) {
            List<BookingWorkflowQueries.OwnedBooking> found = ShardContext.call(shard,
                    () -> readTx.execute(status -> bookings.findOwned(providerId, selected)));
            owned.addAll(found);
            byShard.put(shard, found.stream().map(BookingWorkflowQueries.OwnedBooking::bookingId).toList());
        }

        Set<UUID> missing = new LinkedHashSet<>(selected);
        owned.forEach(booking -> missing.remove(booking.bookingId()));
        if (!missing.isEmpty()) {
            throw new ApiException(CommonErrorCode.RESOURCE_NOT_FOUND, "Some selected bookings don't exist.",
                    missing.stream().map(id -> new ErrorDetail("bookingIds", id + " is not one of your bookings"))
                            .toList());
        }
        List<BookingWorkflowQueries.OwnedBooking> open = owned.stream()
                .filter(booking -> booking.status() != BookingStatus.CANCELLED
                        && booking.status() != BookingStatus.COMPLETED)
                .toList();
        if (!open.isEmpty()) {
            throw new ApiException(CommonErrorCode.STATE_CONFLICT,
                    "Only cancelled or completed bookings can be archived.",
                    open.stream().map(booking -> new ErrorDetail("bookingIds",
                            booking.bookingId() + " is " + booking.status())).toList());
        }

        // A finished booking stays finished and stays the provider's, so the check above still holds here.
        int newlyArchived = 0;
        for (Map.Entry<String, List<UUID>> shard : byShard.entrySet()) {
            if (!shard.getValue().isEmpty()) {
                newlyArchived += ShardContext.call(shard.getKey(),
                        () -> tx.execute(status -> bookings.archiveFinished(shard.getValue())));
            }
        }
        return new BookingWorkflow.ArchiveResult(List.copyOf(selected), newlyArchived);
    }

    private static BookingWorkflow.Row row(BookingWorkflowRow found) {
        Booking booking = found.booking();
        Quote quote = found.quote();
        return new BookingWorkflow.Row(booking.getBookingId(), booking.getBookingCode(), booking.getStatus(),
                booking.isArchivedFromWorkflow(), found.branchId(), found.branchName(), quote.getRoomId(),
                found.roomName(), booking.getCustomerEmail(), booking.getCustomerPhone(), quote.getCheckInDate(),
                quote.getCheckOutDate(), quote.getQuantity(), quote.getAdults(), quote.getChildren(),
                BookingAccess.paymentStatus(quote, found.payment()), booking.getCreatedAt());
    }

    /**
     * The last row of a page, and the tab and branch it was listed under: base64url of
     * {@code tab|branchId|createdAt|bookingId}. A cursor from another tab or branch is rejected.
     */
    private record Cursor(BookingWorkflow.Tab tab, UUID branchId, Instant createdAt, UUID bookingId) {

        String encode() {
            String raw = tab + "|" + (branchId == null ? "" : branchId) + "|" + createdAt + "|" + bookingId;
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        }

        static Cursor decode(String value, BookingWorkflow.Tab tab, UUID branchId) {
            try {
                String[] parts = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)
                        .split("\\|", -1);
                Cursor cursor = new Cursor(BookingWorkflow.Tab.valueOf(parts[0]),
                        parts[1].isEmpty() ? null : UUID.fromString(parts[1]), Instant.parse(parts[2]),
                        UUID.fromString(parts[3]));
                if (parts.length == 4 && cursor.tab() == tab && Objects.equals(cursor.branchId(), branchId)) {
                    return cursor;
                }
            } catch (RuntimeException ignored) {
                // falls through: not a cursor of ours
            }
            throw new ApiException(CommonErrorCode.INVALID_CURSOR,
                    "The cursor isn't from this list. Load the first page again.");
        }
    }
}
