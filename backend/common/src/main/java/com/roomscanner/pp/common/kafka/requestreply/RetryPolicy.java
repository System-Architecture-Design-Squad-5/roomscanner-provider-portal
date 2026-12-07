package com.roomscanner.pp.common.kafka.requestreply;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Timeout per attempt, attempt limit, backoff before each resend and the overall budget (the request's
 * {@code deadline} = send time + {@code overall}). Use {@link RetryBudget} for the contract's values.
 *
 * @param backoffs {@code backoffs.get(i)} is the wait before attempt {@code i + 2}
 */
public record RetryPolicy(Duration perAttemptTimeout, int maxAttempts, List<Duration> backoffs, Duration overall) {

    public RetryPolicy {
        Objects.requireNonNull(perAttemptTimeout, "perAttemptTimeout");
        Objects.requireNonNull(overall, "overall");
        backoffs = List.copyOf(backoffs);
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1");
        }
        if (backoffs.size() < maxAttempts - 1) {
            throw new IllegalArgumentException("need a backoff for each resend");
        }
    }

    /** Wait before sending attempt {@code nextAttempt} (2, 3, ...). */
    public Duration backoffBefore(int nextAttempt) {
        return backoffs.get(nextAttempt - 2);
    }
}
