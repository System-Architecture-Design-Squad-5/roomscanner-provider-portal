package com.roomscanner.pp.common.types;

/** Whether money went back to the customer (api-contract {@code 02-shared-types.md}, PP-MONEY-M03). */
public enum ReturnPaymentStatus {
    NOT_REQUIRED,
    PENDING,
    SUCCEEDED,
    FAILED
}
