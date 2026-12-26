package com.roomscanner.pp.booking.config;

import java.time.Clock;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** booking-wide beans: the clock (replaced in tests) and scheduling for holds, the outbox and stay completion. */
@Configuration
@EnableScheduling
@EnableConfigurationProperties({HoldProperties.class, OutboxProperties.class, CompletionProperties.class})
public class BookingConfig {

    /**
     * UTC, in whole microseconds: PostgreSQL's {@code timestamptz} keeps microseconds, so a time in a reply (a
     * booking's {@code createdAt}, a cancellation's {@code cancelledAt}, a hold's {@code holdExpiresAt}) is the same
     * value a later read of that row returns.
     */
    @Bean
    public Clock clock() {
        return inMicroseconds(Clock.systemUTC());
    }

    /** {@code base}, rounded down to the microsecond. Linux clocks give nanoseconds; macOS clocks microseconds. */
    static Clock inMicroseconds(Clock base) {
        return Clock.tick(base, Duration.ofNanos(1_000));
    }
}
