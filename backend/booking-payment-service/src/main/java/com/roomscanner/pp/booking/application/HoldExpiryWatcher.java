package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.config.HoldProperties;
import com.roomscanner.pp.booking.integration.HoldExpiryKeys;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Releases quote holds whose 15 minutes are over (report Table 5.1), in two ways:
 * <ul>
 *   <li><b>Redis expiry signal:</b> the hold's {@code hold:} key expires in Cache Redis, and the hold is released
 *       within about a second.</li>
 *   <li><b>Sweeper:</b> every {@code pp.booking.holds.sweep-interval} (30 s), releases any overdue hold that is still
 *       active, in case Redis was down, the key was never set or the event was missed.</li>
 * </ul>
 * Both go through {@link QuoteHoldService#expire}, which releases a hold once and only touches {@code ACTIVE}
 * quotes. A {@code PENDING_APPROVAL} booking has consumed its quote, so it never expires (PP-BOOK-S02).
 */
@Component
public class HoldExpiryWatcher {

    private static final Logger log = LoggerFactory.getLogger(HoldExpiryWatcher.class);

    private final QuoteHoldService holds;
    private final int batchSize;

    public HoldExpiryWatcher(QuoteHoldService holds, HoldProperties properties) {
        this.holds = holds;
        this.batchSize = properties.sweepBatchSize();
    }

    /** Called for every expired Cache Redis key; ignores keys that aren't hold keys. */
    public void onExpiredKey(String key) {
        HoldExpiryKeys.parse(key)
                .filter(hold -> CountryShards.isShard(hold.shard()))
                .ifPresent(hold -> expire(hold.shard(), hold.quoteId(), "Redis expiry"));
    }

    /** Releases every overdue active hold, shard by shard. Returns how many this call released. */
    @Scheduled(initialDelayString = "${pp.booking.holds.sweep-interval:30s}",
               fixedDelayString = "${pp.booking.holds.sweep-interval:30s}")
    public int sweep() {
        int released = 0;
        for (String shard : CountryShards.SHARDS) {
            try {
                for (UUID quoteId : holds.overdueHolds(shard, batchSize)) {
                    if (expire(shard, quoteId, "sweeper")) {
                        released++;
                    }
                }
            } catch (RuntimeException e) {
                log.error("Hold sweep failed in {}; the next sweep retries", shard, e);
            }
        }
        return released;
    }

    private boolean expire(String shard, UUID quoteId, String trigger) {
        try {
            boolean released = holds.expire(shard, quoteId);
            if (released) {
                log.info("Released the expired hold of quote {} ({}, {})", quoteId, shard, trigger);
            }
            return released;
        } catch (RuntimeException e) {
            log.error("Could not release the hold of quote {} ({}); the sweeper retries", quoteId, shard, e);
            return false;
        }
    }
}
