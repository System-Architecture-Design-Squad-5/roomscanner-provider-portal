package com.roomscanner.pp.common.kafka.requestreply;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.pp.common.error.ApiError;
import com.roomscanner.pp.common.error.ErrorBody;
import com.roomscanner.pp.common.kafka.envelope.Envelope;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeFactory;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeValidator;
import com.roomscanner.pp.common.kafka.envelope.MessageKind;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaOperations;

/**
 * Sends a Kafka request and waits for its reply, with the contract's resend policy (04-kafka.md §3–4).
 *
 * <ol>
 *   <li>Stores {@code pending:{source}:{type}:{correlationId}} in Redis, then produces attempt 1.</li>
 *   <li>Resends after a publish failure, an attempt timeout or a {@code 503}/{@code 504} reply to the latest
 *       attempt: new {@code messageId}, {@code attempt + 1}, same {@code correlationId}, {@code traceId},
 *       payload, {@code deadline} and {@code idempotencyKey}. Waits the policy's backoff first and stops at the
 *       attempt limit or the deadline.</li>
 *   <li>The service's reply listener passes every reply to {@link #onReply}. A final reply to any sent attempt
 *       completes the request. If another instance consumed the reply, it stores it in the pending record and
 *       this instance picks it up by polling.</li>
 *   <li>When retries run out the future fails with {@link RequestFailedException} (503 to the frontend).</li>
 * </ol>
 *
 * <pre>{@code
 * MembershipResult m = requester.call(
 *         KafkaRequest.of("rs.membership.request.v1", "rs.membership.response.v1", "GET_MEMBERSHIP",
 *                 customerId, new GetMembership(customerId), RetryBudget.MEMBERSHIP_IN_QUOTE),
 *         MembershipResult.class);
 * }</pre>
 */
public class KafkaRequester implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(KafkaRequester.class);

    private final KafkaOperations<String, String> kafka;
    private final EnvelopeFactory factory;
    private final EnvelopeJson json;
    private final PendingStore store;
    private final String responderSource;
    private final String instanceId;
    private final Duration pollInterval;
    private final ScheduledExecutorService scheduler;
    private final Map<String, InFlight> inFlight = new ConcurrentHashMap<>();

    /**
     * @param responderSource the {@code source} replies must carry ({@code CP})
     * @param instanceId this instance, recorded as {@code waiterInstanceId}
     * @param pollInterval how often to check the pending record for a reply consumed by another instance
     */
    public KafkaRequester(KafkaOperations<String, String> kafka, EnvelopeFactory factory, EnvelopeJson json,
            PendingStore store, String responderSource, String instanceId, Duration pollInterval) {
        this.kafka = kafka;
        this.factory = factory;
        this.json = json;
        this.store = store;
        this.responderSource = responderSource;
        this.instanceId = instanceId;
        this.pollInterval = pollInterval;
        this.scheduler = Executors.newScheduledThreadPool(2, r -> {
            Thread t = new Thread(r, "pp-kafka-requester");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * Sends the request. The future completes with the final reply ({@code OK}, or an {@code ERROR} that is not
     * retryable), or fails with {@link RequestFailedException}.
     */
    public CompletableFuture<Envelope<JsonNode>> send(KafkaRequest request) {
        Instant deadline = factory.now().plus(request.policy().overall());
        Envelope<JsonNode> first = factory.request(request.type(), request.replyTo(), json.toTree(request.payload()),
                deadline, request.traceId(), request.idempotencyKey());
        EnvelopeValidator.validate(first, MessageKind.REQUEST);

        String key = PendingStore.key(factory.source(), request.type(), first.correlationId());
        store.create(new PendingRequest(factory.source(), request.type(), first.correlationId(),
                EnvelopeFactory.resultTypeOf(request.type()), responderSource, first.traceId(),
                first.idempotencyKey(), first.deadline(), first.payload(), instanceId, Set.of(), null));

        InFlight f = new InFlight(request, key, first);
        inFlight.put(key, f);
        long poll = pollInterval.toMillis();
        f.poller = scheduler.scheduleWithFixedDelay(() -> pollStore(f), poll, poll, TimeUnit.MILLISECONDS);
        produce(f, first);
        return f.future;
    }

    /**
     * Sends, waits and returns the {@code OK} payload as {@code resultType}.
     *
     * @throws RequestFailedException when no final reply arrived in time (503)
     * @throws PartnerErrorException when the partner replied with a final error
     */
    public <T> T call(KafkaRequest request, Class<T> resultType) {
        Envelope<JsonNode> reply;
        try {
            reply = send(request).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RequestFailedException(request.type(), null, 0, "interrupted");
        } catch (ExecutionException | CompletionException e) {
            if (e.getCause() instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException(e.getCause());
        }
        if (reply.isError()) {
            throw new PartnerErrorException(request.type(), errorOf(reply));
        }
        return json.payload(reply, resultType);
    }

    /**
     * Hands a reply from the service's reply listener to the waiting request. Returns {@code false} when the
     * reply is ignored: unknown or expired request, late duplicate, or a type, source, trace or causation
     * mismatch.
     */
    public boolean onReply(Envelope<JsonNode> reply) {
        String requestType;
        try {
            requestType = EnvelopeFactory.requestTypeOf(reply.type());
        } catch (IllegalArgumentException e) {
            log.warn("Ignoring reply with unexpected type {}", reply.type());
            return false;
        }
        String key = PendingStore.key(factory.source(), requestType, reply.correlationId());
        Optional<PendingRequest> found = store.find(key);
        if (found.isEmpty()) {
            log.info("Ignoring late or unknown reply {} {}", reply.type(), reply.correlationId());
            return false;
        }
        PendingRequest pending = found.get();
        if (!pending.expectedResponseType().equals(reply.type())
                || !pending.expectedResponder().equals(reply.source())
                || !pending.traceId().equals(reply.traceId())
                || !pending.sentMessageIds().contains(reply.causationId())) {
            log.warn("Ignoring reply {} {} that does not match the pending request", reply.type(),
                    reply.correlationId());
            return false;
        }
        if (pending.result() != null) {
            log.debug("Ignoring duplicate final reply {} {}", reply.type(), reply.correlationId());
            return false;
        }

        InFlight local = inFlight.get(key);
        if (reply.isError() && errorOf(reply).retryable()) {
            if (local != null) {
                onRetryableReply(local, reply.causationId(), errorOf(reply).toString());
            }
            // Otherwise the waiting instance resends when its attempt times out.
            return true;
        }
        if (local != null) {
            complete(local, reply);
        } else {
            store.storeResult(key, json.write(reply));
        }
        return true;
    }

    /** Requests this instance is waiting for. */
    public int inFlightCount() {
        return inFlight.size();
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
        List.copyOf(inFlight.values()).forEach(f -> fail(f, "requester closed"));
    }

    // ---- attempts --------------------------------------------------------------------------------------------

    private void produce(InFlight f, Envelope<JsonNode> attempt) {
        try {
            store.addSentMessage(f.key, attempt.messageId());
            kafka.send(f.request.topic(), f.request.key(), json.write(attempt)).whenComplete((result, ex) -> {
                if (ex != null) {
                    attemptFailed(f, attempt.attempt(), "publish failed: " + ex.getMessage());
                }
            });
        } catch (RuntimeException e) {
            attemptFailed(f, attempt.attempt(), "publish failed: " + e.getMessage());
            return;
        }
        Duration untilDeadline = Duration.between(factory.now(), attempt.deadline());
        Duration timeout = min(f.request.policy().perAttemptTimeout(), untilDeadline);
        schedule(() -> attemptFailed(f, attempt.attempt(), "no reply within " + timeout.toMillis() + " ms"),
                timeout);
    }

    private void onRetryableReply(InFlight f, UUID causationId, String reason) {
        synchronized (f) {
            if (f.done || !causationId.equals(f.current.messageId())) {
                return; // reply to an older attempt: never schedules another resend
            }
            attemptFailed(f, f.current.attempt(), "retryable reply " + reason);
        }
    }

    private void attemptFailed(InFlight f, int attempt, String reason) {
        if (!isCurrent(f, attempt)) {
            return;
        }
        if (completeFromStore(f)) {
            return;
        }
        synchronized (f) {
            if (!isCurrent(f, attempt)) {
                return;
            }
            f.lastFailure = reason;
            int next = attempt + 1;
            RetryPolicy policy = f.request.policy();
            if (next > policy.maxAttempts()) {
                fail(f, reason);
                return;
            }
            Duration backoff = policy.backoffBefore(next);
            if (!factory.now().plus(backoff).isBefore(f.current.deadline())) {
                fail(f, "deadline reached after: " + reason);
                return;
            }
            log.debug("{} {} attempt {} failed ({}), resending in {} ms", f.request.type(),
                    f.current.correlationId(), attempt, reason, backoff.toMillis());
            f.resendScheduled = true;
            schedule(() -> resend(f), backoff);
        }
    }

    private boolean isCurrent(InFlight f, int attempt) {
        synchronized (f) {
            return !f.done && !f.resendScheduled && f.current.attempt() == attempt;
        }
    }

    private void resend(InFlight f) {
        Envelope<JsonNode> next;
        synchronized (f) {
            f.resendScheduled = false;
            if (f.done) {
                return;
            }
            next = factory.resend(f.current);
            f.current = next;
        }
        produce(f, next);
    }

    // ---- completion ------------------------------------------------------------------------------------------

    private void pollStore(InFlight f) {
        synchronized (f) {
            if (f.done) {
                if (f.poller != null) {
                    f.poller.cancel(false); // completed before the poller was registered
                }
                return;
            }
        }
        try {
            completeFromStore(f);
        } catch (RuntimeException e) {
            log.debug("Polling {} failed: {}", f.key, e.getMessage());
        }
    }

    private boolean completeFromStore(InFlight f) {
        Optional<String> stored = store.findResult(f.key);
        if (stored.isEmpty()) {
            return false;
        }
        complete(f, json.read(stored.get()));
        return true;
    }

    private void complete(InFlight f, Envelope<JsonNode> reply) {
        synchronized (f) {
            if (f.done) {
                return;
            }
            f.done = true;
        }
        if (f.poller != null) {
            f.poller.cancel(false);
        }
        inFlight.remove(f.key);
        try {
            store.delete(f.key);
        } catch (RuntimeException e) {
            log.debug("Could not delete {}: {}", f.key, e.getMessage()); // expires anyway
        }
        f.future.complete(reply);
    }

    private void fail(InFlight f, String reason) {
        int attempts;
        synchronized (f) {
            if (f.done) {
                return;
            }
            f.done = true;
            attempts = f.current.attempt();
        }
        if (f.poller != null) {
            f.poller.cancel(false);
        }
        inFlight.remove(f.key);
        log.warn("{} {} failed after {} attempt(s): {}", f.request.type(), f.current.correlationId(), attempts,
                reason);
        f.future.completeExceptionally(
                new RequestFailedException(f.request.type(), f.current.correlationId(), attempts, reason));
    }

    private ApiError errorOf(Envelope<JsonNode> reply) {
        return json.mapper().convertValue(reply.payload(), ErrorBody.class).error();
    }

    private void schedule(Runnable task, Duration delay) {
        try {
            scheduler.schedule(task, Math.max(0, delay.toMillis()), TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException e) {
            log.debug("Requester is shut down; dropping scheduled task");
        }
    }

    private static Duration min(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    /** Mutable state of one request on this instance. Guarded by its own monitor. */
    private static final class InFlight {
        final KafkaRequest request;
        final String key;
        final CompletableFuture<Envelope<JsonNode>> future = new CompletableFuture<>();
        Envelope<JsonNode> current;
        boolean done;
        boolean resendScheduled;
        String lastFailure;
        volatile ScheduledFuture<?> poller;

        InFlight(KafkaRequest request, String key, Envelope<JsonNode> first) {
            this.request = request;
            this.key = key;
            this.current = first;
        }
    }
}
