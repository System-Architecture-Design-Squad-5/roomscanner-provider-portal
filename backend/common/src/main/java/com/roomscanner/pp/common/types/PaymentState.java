package com.roomscanner.pp.common.types;

/**
 * Payer-side payment state CP reports with a booking (api-contract {@code 02-shared-types.md}): {@code SIMULATED_ISSUED}
 * with SIMULATED, {@code CAPTURED} with DIRECT, {@code CAPTURED_HELD} with ESCROW.
 */
public enum PaymentState {
    SIMULATED_ISSUED,
    CAPTURED,
    CAPTURED_HELD
}
