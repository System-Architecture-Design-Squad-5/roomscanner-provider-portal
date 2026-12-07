package com.roomscanner.pp.common.kafka.requestreply;

import static java.time.Duration.ofMillis;
import static java.time.Duration.ofSeconds;

import java.time.Duration;
import java.util.List;

/** The contract's resend policies (04-kafka.md §4, INT-U03). */
public enum RetryBudget {

    /** Search and other reads ({@code SEARCH_*}, {@code GET_*}, {@code LIST_*}, {@code GET_MEMBERSHIP}): 3 s × 3. */
    READ(ofSeconds(3), 3, List.of(ofMillis(500), ofSeconds(1)), ofSeconds(12)),

    /** {@code CREATE_QUOTE}, {@code CREATE_BOOKING}, {@code CANCEL_BOOKING}: 10 s × 3. */
    WRITE(ofSeconds(10), 3, List.of(ofSeconds(2), ofSeconds(4)), ofSeconds(45)),

    /** {@code GET_RATING_STATISTICS} (PP-RATING-U02): 5 s × 3. */
    RATING(ofSeconds(5), 3, List.of(ofSeconds(1), ofSeconds(2)), ofSeconds(20)),

    /** {@code GET_MEMBERSHIP} while serving a quote or booking: 3 s × 2, deadline = send time + 7 s. */
    MEMBERSHIP_IN_QUOTE(ofSeconds(3), 2, List.of(ofMillis(500)), ofSeconds(7));

    private final RetryPolicy policy;

    RetryBudget(Duration perAttempt, int maxAttempts, List<Duration> backoffs, Duration overall) {
        this.policy = new RetryPolicy(perAttempt, maxAttempts, backoffs, overall);
    }

    public RetryPolicy policy() {
        return policy;
    }
}
