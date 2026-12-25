package com.roomscanner.pp.booking.application.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.CancelledBy;
import com.roomscanner.pp.common.types.EscrowReleaseStatus;
import com.roomscanner.pp.common.types.PaymentMode;
import com.roomscanner.pp.common.types.ReturnPaymentStatus;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/** Approval and cancellation of a booking (#203): what comes in, and the booking's state afterwards. */
public final class BookingDecisions {

    private BookingDecisions() {
    }

    /** The receptionist's {@code POST /bookings/{id}/cancel} body. The reason is optional. */
    public record CancelRequest(@Size(max = 500) String reason) {
    }

    /**
     * A customer's cancellation (PP-OP-09 {@code CANCEL_BOOKING}), as #205's Kafka handler passes it on.
     * {@code sourcePlatform} is the authenticated partner that sent it; only the CP that made the booking, for the
     * customer who made it, can cancel it.
     */
    public record CustomerCancel(String sourcePlatform, UUID bookingId, String customerId, String reason) {
    }

    /** The booking after the decision. {@code cancellation} is present only for a cancelled booking. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Outcome(UUID bookingId, String bookingCode, BookingStatus status, Cancellation cancellation,
                          PaymentStatus payment, Instant updatedAt) {
    }

    /** CancellationInfo (02-shared-types). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Cancellation(CancelledBy cancelledBy, String reason, Instant cancelledAt) {
    }

    /** The money side (02-shared-types PaymentInfo, abridged). {@code escrowStatus} is for ESCROW only. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PaymentStatus(PaymentMode mode, String orderId, String originalPaymentReference,
                                EscrowReleaseStatus escrowStatus, ReturnPaymentStatus returnPaymentStatus) {
    }
}
