package com.roomscanner.pp.common.types;

/** Where an escrow payment is (api-contract {@code 02-shared-types.md}, PP-05). A new ESCROW booking starts HELD. */
public enum EscrowReleaseStatus {
    HELD,
    RELEASE_PENDING,
    RELEASED,
    RELEASE_FAILED,
    REFUNDED
}
