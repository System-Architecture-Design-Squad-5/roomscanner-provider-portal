package com.roomscanner.pp.booking.config;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** booking-wide beans: the clock (replaced in tests) and scheduling for the hold sweeper. */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(HoldProperties.class)
public class BookingConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
