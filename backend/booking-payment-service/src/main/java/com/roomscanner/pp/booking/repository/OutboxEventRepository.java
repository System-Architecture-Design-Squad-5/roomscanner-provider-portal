package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.OutboxEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Data access for {@code OutboxEvent}, in the shard set in {@code ShardContext} by the caller. */
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    /** The booking's highest event sequence so far, 0 if none. Call under the booking lock. */
    @Query("select coalesce(max(e.sequence), 0) from OutboxEvent e where e.bookingId = :bookingId")
    int lastSequence(@Param("bookingId") UUID bookingId);

    /** Whether an event of this type has been queued for the booking (e.g. its {@code BOOKING_CONFIRMED}). */
    boolean existsByBookingIdAndEventType(UUID bookingId, String eventType);

    /** Unpublished events, oldest first. */
    List<OutboxEvent> findByPublishedAtIsNullOrderByIdAsc(Limit limit);

    /**
     * Takes this shard's relay lock for the current transaction if no one holds it ({@code true}), so only one
     * booking instance relays at a time and a booking's events go out in order. Released at commit or rollback,
     * also when the instance dies.
     */
    @Query(nativeQuery = true, value = "SELECT pg_try_advisory_xact_lock(:key)")
    boolean tryRelayLock(@Param("key") long key);
}
