package com.roomscanner.pp.booking.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/**
 * The service clock gives times PostgreSQL stores exactly (microseconds), so a time in a reply is the time a later
 * read returns. On Linux the system clock has nanoseconds: the live Docker run replied {@code cancelledAt}
 * {@code ...47.276092544Z} while the row held {@code ...47.276092Z}.
 */
class BookingConfigTest {

    @Test
    void timesAreRoundedDownToTheMicrosecond() {
        Clock nanosecondClock = Clock.fixed(Instant.parse("2026-12-23T17:36:47.276092544Z"), ZoneOffset.UTC);

        assertThat(BookingConfig.inMicroseconds(nanosecondClock).instant())
                .isEqualTo(Instant.parse("2026-12-23T17:36:47.276092Z"));
    }

    @Test
    void theServiceClockIsUtcInWholeMicroseconds() {
        Clock clock = new BookingConfig().clock();

        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
        assertThat(clock.instant().getNano() % 1_000).isZero();
    }
}
