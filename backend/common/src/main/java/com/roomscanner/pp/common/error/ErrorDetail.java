package com.roomscanner.pp.common.error;

/** One field-level problem in {@code error.details}. */
public record ErrorDetail(String field, String issue) {
}
