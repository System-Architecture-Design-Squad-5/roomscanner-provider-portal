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
import com.roomscanner.pp.booking.repository.BranchInfoRepository;
import com.roomscanner.pp.booking.repository.PaymentRepository;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.sharding.ShardContext;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.CancelledBy;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * What approval and cancellation share: finding the booking's shard, checking that the caller owns the booking,
 * and describing the booking afterwards. A booking that isn't the caller's is reported as not found, so nobody
 * learns that another provider's or customer's booking exists.
 */
@Component
class BookingAccess {

    private final BookingRepository bookings;
    private final BranchInfoRepository branches;
    private final PaymentRepository payments;
    private final BookingStatusHistoryRepository history;

    BookingAccess(BookingRepository bookings, BranchInfoRepository branches, PaymentRepository payments,
                  BookingStatusHistoryRepository history) {
        this.bookings = bookings;
        this.branches = branches;
        this.payments = payments;
        this.history = history;
    }

    /** The shard that holds the booking. */
    String shardOf(UUID bookingId) {
        if (bookingId != null) {
            for (String shard : CountryShards.SHARDS) {
                if (Boolean.TRUE.equals(ShardContext.call(shard, () -> bookings.existsById(bookingId)))) {
                    return shard;
                }
            }
        }
        throw notFound();
    }

    /** The room's branch, if it belongs to this provider. */
    BranchInfo branchOwnedBy(UUID providerId, RoomInventory room) {
        return branches.findById(room.getBranchId())
                .filter(branch -> branch.getProviderId().equals(providerId))
                .orElseThrow(BookingAccess::notFound);
    }

    /** The room's branch, whoever owns it. */
    BranchInfo branchOf(RoomInventory room) {
        return branches.findById(room.getBranchId()).orElseThrow(BookingAccess::notFound);
    }

    /** The booking's status, cancellation and money state, for the reply. */
    BookingDecisions.Outcome outcome(Booking booking, Quote quote) {
        Payment payment = payments.findById(quote.getQuoteId()).orElseThrow();
        BookingDecisions.Cancellation cancellation = booking.getStatus() != BookingStatus.CANCELLED ? null
                : history.findFirstByBookingIdAndToStatusOrderByChangedAtDesc(booking.getBookingId(),
                        BookingStatus.CANCELLED).map(BookingAccess::cancellation).orElse(null);
        return new BookingDecisions.Outcome(booking.getBookingId(), booking.getBookingCode(), booking.getStatus(),
                cancellation, paymentStatus(quote, payment), booking.getUpdatedAt());
    }

    /** CancellationInfo from the booking's CANCELLED history row. */
    static BookingDecisions.Cancellation cancellation(BookingStatusHistory row) {
        return new BookingDecisions.Cancellation(row.getActor() == ActorType.CUSTOMER ? CancelledBy.CUSTOMER
                : CancelledBy.RECEPTIONIST, row.getReason(), row.getChangedAt());
    }

    static BookingDecisions.PaymentStatus paymentStatus(Quote quote, Payment payment) {
        return new BookingDecisions.PaymentStatus(quote.getPaymentMode(), payment.getOrderId(),
                payment.getPaymentReference(), payment.getEscrowStatus(), payment.getReturnPaymentStatus());
    }

    static ApiException notFound() {
        return new ApiException(CommonErrorCode.RESOURCE_NOT_FOUND, "There is no such booking.");
    }

    static ApiException stateConflict(Booking booking, String action) {
        return new ApiException(CommonErrorCode.STATE_CONFLICT,
                "A " + booking.getStatus() + " booking can't be " + action + ".")
                .with("status", booking.getStatus().name());
    }
}
