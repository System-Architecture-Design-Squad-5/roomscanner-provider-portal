package com.roomscanner.pp.common.error;

/** The standard error body: {@code { "error": { ... } }}. */
public record ErrorBody(ApiError error) {
}
