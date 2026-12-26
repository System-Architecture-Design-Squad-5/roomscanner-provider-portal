package com.roomscanner.pp.booking.integration;

import com.roomscanner.pp.common.types.EscrowReleaseStatus;
import java.util.UUID;

/**
 * The escrow release after approval (PP-MONEY-U01 operation 3; PP-05 step 3): move the held, captured payment to
 * the provider's connected account. Approval calls it outside any database transaction, between recording the
 * approval and queuing {@code BOOKING_CONFIRMED}.
 *
 * <p>#207 implements it with Stripe ({@code Transfer.create} with {@code source_transaction} = the charge and the
 * idempotency key {@code bookingId:release}) and replaces {@link PendingEscrowTransfers}.
 */
public interface EscrowTransfers {

    /** What to release: the booking's captured charge, its total, and the provider's connected account. */
    record Release(UUID bookingId, String idempotencyKey, String chargeReference, long amountMinor, String currency,
                   String destinationAccount) {
    }

    /**
     * What the attempt found: {@code RELEASED} with the transfer ID, {@code RELEASE_FAILED} with the gateway's
     * cause, or {@code RELEASE_PENDING} when the result isn't known (a timeout leaves the release pending).
     */
    record Result(EscrowReleaseStatus status, String transferReference, String failureCause) {

        public static Result pending() {
            return new Result(EscrowReleaseStatus.RELEASE_PENDING, null, null);
        }
    }

    Result release(Release release);
}
