package com.roomscanner.pp.common.types;

/**
 * How the customer pays (api-contract {@code 02-shared-types.md} PaymentMode). Squad 5 CP uses {@code ESCROW} only;
 * the others stay valid for schema compatibility.
 */
public enum PaymentMode {
    SIMULATED,
    DIRECT,
    ESCROW
}
