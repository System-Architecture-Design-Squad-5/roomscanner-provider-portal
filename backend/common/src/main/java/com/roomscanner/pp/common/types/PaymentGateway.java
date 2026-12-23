package com.roomscanner.pp.common.types;

/** Payment gateway (api-contract {@code 02-shared-types.md}, D-07). Squad 5 CP uses {@code STRIPE_SANDBOX}. */
public enum PaymentGateway {
    NONE,
    PAYPAL_SANDBOX,
    STRIPE_SANDBOX
}
