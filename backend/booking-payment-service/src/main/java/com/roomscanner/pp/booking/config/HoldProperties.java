package com.roomscanner.pp.booking.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Quote hold settings ({@code pp.booking.holds.*}).
 *
 * @param ttl            how long a quote holds rooms (PP-OP-05: 15 minutes)
 * @param sweepInterval  how often the sweeper releases holds whose Redis expiry signal was lost
 * @param sweepBatchSize how many overdue holds one sweep releases per shard
 * @param redisExpiry    {@code false} turns off the Redis expiry keys and listener; the sweeper still runs
 */
@ConfigurationProperties("pp.booking.holds")
public record HoldProperties(@DefaultValue("15m") Duration ttl,
                             @DefaultValue("30s") Duration sweepInterval,
                             @DefaultValue("100") int sweepBatchSize,
                             @DefaultValue("true") boolean redisExpiry) {
}
