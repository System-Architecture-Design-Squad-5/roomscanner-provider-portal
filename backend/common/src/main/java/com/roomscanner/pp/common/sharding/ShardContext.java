package com.roomscanner.pp.common.sharding;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * The shard (Postgres schema) for the current thread. {@link ShardRoutingDataSource} reads it when a
 * connection is taken, so set it <b>before</b> the transaction starts, i.e. outside the
 * {@code @Transactional} method:
 *
 * <pre>{@code
 * Booking booking = ShardContext.call("shard_vn", () -> bookingService.create(command));
 * }</pre>
 *
 * Without a shard, connections go to the {@code global} schema.
 */
public final class ShardContext {

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private ShardContext() {
    }

    /** The current shard, or {@code null} (= global). */
    public static String current() {
        return CURRENT.get();
    }

    public static void run(String shard, Runnable task) {
        call(shard, () -> {
            task.run();
            return null;
        });
    }

    public static <T> T call(String shard, Supplier<T> task) {
        Objects.requireNonNull(shard, "shard");
        String previous = CURRENT.get();
        CURRENT.set(shard);
        try {
            return task.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }
}
