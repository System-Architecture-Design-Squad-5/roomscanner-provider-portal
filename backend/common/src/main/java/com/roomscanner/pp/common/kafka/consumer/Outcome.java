package com.roomscanner.pp.common.kafka.consumer;

import com.roomscanner.pp.common.error.ApiError;

/** What a request handler returns: a result payload, or a business error. */
public sealed interface Outcome {

    static Outcome ok(Object payload) {
        return new Ok(payload);
    }

    static Outcome error(ApiError error) {
        return new Error(error);
    }

    record Ok(Object payload) implements Outcome {
    }

    record Error(ApiError error) implements Outcome {
    }
}
