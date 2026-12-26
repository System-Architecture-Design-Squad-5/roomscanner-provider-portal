package com.roomscanner.pp.common.types;

/**
 * Premium discount type (api-contract {@code 02-shared-types.md}): {@code PERCENTAGE} has a value of 1-100,
 * {@code FIXED_PER_NIGHT} has a value in minor units off each room-night.
 */
public enum DiscountType {
    PERCENTAGE,
    FIXED_PER_NIGHT
}
