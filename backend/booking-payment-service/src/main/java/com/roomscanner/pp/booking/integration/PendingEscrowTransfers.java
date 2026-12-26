package com.roomscanner.pp.booking.integration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Stand-in until #207 connects Stripe: every release stays {@code RELEASE_PENDING}, which the contract allows when
 * the transfer result isn't known yet. Approval still confirms the booking and notifies CP.
 */
@Component
class PendingEscrowTransfers implements EscrowTransfers {

    private static final Logger log = LoggerFactory.getLogger(PendingEscrowTransfers.class);

    @Override
    public Result release(Release release) {
        log.info("Escrow release for booking {} left pending: the Stripe transfer isn't connected yet (#207)",
                release.bookingId());
        return Result.pending();
    }
}
