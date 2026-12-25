package com.roomscanner.pp.booking.application.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.roomscanner.pp.booking.domain.ActorType;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The receptionist's booking workflow (PP-ROOM-M02): the status tabs and archived view (#198), one booking's
 * details (#198) and archiving a selection (#265).
 */
public final class BookingWorkflow {

    private BookingWorkflow() {
    }

    /** The booking board's tabs: one per status, plus the archived view. */
    public enum Tab {
        PENDING_APPROVAL(BookingStatus.PENDING_APPROVAL),
        CONFIRMED(BookingStatus.CONFIRMED),
        COMPLETED(BookingStatus.COMPLETED),
        CANCELLED(BookingStatus.CANCELLED),
        /** Archived bookings of any status. */
        ARCHIVED(null);

        private final BookingStatus status;

        Tab(BookingStatus status) {
            this.status = status;
        }

        /** The status this tab lists, or null for the archived view. */
        public BookingStatus status() {
            return status;
        }
    }

    /** One row of a tab: code, guest, stay, room, status and payment (the booking frontend's BookingBoard). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Row(UUID bookingId, String bookingCode, BookingStatus status, boolean archived, UUID branchId,
                      String branchName, UUID roomId, String roomName, String guestEmail, String guestPhone,
                      LocalDate checkInDate, LocalDate checkOutDate, int quantity, int adults, int children,
                      BookingDecisions.PaymentStatus payment, Instant createdAt) {
    }

    /** A page of rows, as the contract pages lists (01-conventions §6). */
    public record Page(List<Row> items, PageInfo pageInfo) {
    }

    /** {@code nextCursor} is null on the last page. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PageInfo(int limit, String nextCursor, boolean hasMore) {
    }

    /** How many bookings each tab holds, for the tab labels. Every tab is present, 0 if empty. */
    public record Counts(Map<Tab, Long> tabs) {
    }

    /** Everything the booking detail panel shows (the booking frontend's BookingDetailDrawer). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Detail(UUID bookingId, String bookingCode, BookingStatus status, boolean archived,
                         String customerId, Guest guest, Membership membership, UUID branchId, String branchName,
                         UUID roomId, String roomName, LocalDate checkInDate, LocalDate checkOutDate, int quantity,
                         int adults, int children, String specialRequest, PriceBreakdown priceBreakdown,
                         BookingDecisions.PaymentStatus payment, BookingDecisions.Cancellation cancellation,
                         List<StatusChange> history, Instant createdAt, Instant updatedAt) {
    }

    /** The customer's contact details as CP sent them with the booking. */
    public record Guest(String email, String phone, String countryOfResidence) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Membership(MembershipTier tier, MembershipStatus status, Instant validUntil) {
    }

    /** 02-shared-types PriceBreakdown: the price the customer paid, fixed at quote time. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PriceBreakdown(int nights, int quantity, Money unitPricePerNight,
                                 Money subtotal, QuoteHolds.Discount discount,
                                 Money total) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record StatusChange(BookingStatus toStatus, ActorType actor, String reason, Instant changedAt) {
    }

    /** {@code POST /bookings/archive}: 1 to 100 bookings. */
    public record ArchiveRequest(@NotNull @NotEmpty @Size(max = 100) List<@NotNull UUID> bookingIds) {
    }

    /** The selection's bookings, all archived now; {@code newlyArchived} excludes those that already were. */
    public record ArchiveResult(List<UUID> bookingIds, int newlyArchived) {
    }
}
