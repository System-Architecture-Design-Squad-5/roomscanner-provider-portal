package com.roomscanner.pp.booking.config;

import java.time.LocalTime;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Stay completion settings ({@code pp.booking.completion.*}, #289).
 *
 * @param cron      when the job looks for stays to complete (UTC; {@code -} turns it off). Every 15 minutes, so it
 *                  runs at 02:00 in each branch's time zone and catches up soon after an instance was down.
 * @param runAt     branch local time on the day after checkout from which a confirmed stay is completed (PP-04:
 *                  the nightly job at 02:00 branch local time)
 * @param batchSize how many stays one run completes per shard before it looks for more
 */
@ConfigurationProperties("pp.booking.completion")
public record CompletionProperties(@DefaultValue("0 */15 * * * *") String cron,
                                   @DefaultValue("02:00") LocalTime runAt,
                                   @DefaultValue("100") int batchSize) {
}
