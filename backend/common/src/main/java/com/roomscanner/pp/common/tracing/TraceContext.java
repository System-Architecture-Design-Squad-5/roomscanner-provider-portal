package com.roomscanner.pp.common.tracing;

import java.util.UUID;
import java.util.concurrent.Callable;
import org.slf4j.MDC;

/**
 * The business-flow {@code traceId} of the current thread, kept in the logging MDC under {@value #MDC_KEY}.
 * The same ID appears in REST logs and in Kafka envelopes.
 *
 * <p>Add {@code %X{traceId}} to the log pattern to print it.
 */
public final class TraceContext {

    public static final String MDC_KEY = "traceId";
    public static final String HEADER = "X-Trace-Id";

    private TraceContext() {
    }

    /** The current trace ID, or {@code null} if none is set. */
    public static UUID current() {
        return parse(MDC.get(MDC_KEY));
    }

    /** The current trace ID, or a new random one. */
    public static UUID currentOrNew() {
        UUID current = current();
        return current != null ? current : UUID.randomUUID();
    }

    /** Runs {@code task} with {@code traceId} set, then restores the previous value. */
    public static void run(UUID traceId, Runnable task) {
        String previous = MDC.get(MDC_KEY);
        set(traceId);
        try {
            task.run();
        } finally {
            restore(previous);
        }
    }

    /** Like {@link #run} but returns a value. */
    public static <T> T call(UUID traceId, Callable<T> task) throws Exception {
        String previous = MDC.get(MDC_KEY);
        set(traceId);
        try {
            return task.call();
        } finally {
            restore(previous);
        }
    }

    public static void set(UUID traceId) {
        if (traceId == null) {
            MDC.remove(MDC_KEY);
        } else {
            MDC.put(MDC_KEY, traceId.toString());
        }
    }

    public static void clear() {
        MDC.remove(MDC_KEY);
    }

    /** Parses a trace ID; returns {@code null} for missing or invalid values. */
    public static UUID parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void restore(String previous) {
        if (previous == null) {
            MDC.remove(MDC_KEY);
        } else {
            MDC.put(MDC_KEY, previous);
        }
    }
}
