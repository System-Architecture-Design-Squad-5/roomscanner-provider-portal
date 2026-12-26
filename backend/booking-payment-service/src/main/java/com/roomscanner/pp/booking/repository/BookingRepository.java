package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.Booking;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Data access for {@code Booking}, in the shard set in {@code ShardContext} by the caller. */
public interface BookingRepository extends JpaRepository<Booking, UUID>, BookingWorkflowQueries {

    /** The booking made from this quote, if any (one at most). */
    Optional<Booking> findByQuoteId(UUID quoteId);

    boolean existsByBookingCode(String bookingCode);

    /**
     * Locks the booking ({@code SELECT ... FOR UPDATE}) for a status change. Load it this way first in the
     * transaction: an entity already read without the lock would keep its old state.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.bookingId = :bookingId")
    Optional<Booking> lockById(@Param("bookingId") UUID bookingId);

    /** The room a booking reserved (through its quote), without loading the booking. */
    @Query("select q.roomId from Booking b, Quote q where q.quoteId = b.quoteId and b.bookingId = :bookingId")
    Optional<UUID> findRoomIdOf(@Param("bookingId") UUID bookingId);

    /**
     * Archives these bookings from the receptionist's workflow (PP-ROOM-M02) if they are finished and not archived
     * yet. Only the flag changes: status, {@code updatedAt}, payment and inventory stay as they are.
     */
    @Modifying
    @Query("""
            update Booking b set b.archivedFromWorkflow = true
            where b.bookingId in :bookingIds and b.archivedFromWorkflow = false
              and b.status in (com.roomscanner.pp.common.types.BookingStatus.CANCELLED,
                               com.roomscanner.pp.common.types.BookingStatus.COMPLETED)""")
    int archiveFinished(@Param("bookingIds") Collection<UUID> bookingIds);

    /** Confirmed bookings, last changed between {@code since} and {@code before}, with no queued event of this type. */
    @Query("""
            select b.bookingId from Booking b
            where b.status = com.roomscanner.pp.common.types.BookingStatus.CONFIRMED
              and b.updatedAt >= :since and b.updatedAt < :before
              and not exists (select 1 from OutboxEvent e where e.bookingId = b.bookingId and e.eventType = :eventType)""")
    List<UUID> findConfirmedWithoutEvent(@Param("eventType") String eventType, @Param("since") Instant since,
                                         @Param("before") Instant before);

    /**
     * Confirmed stays whose checkout date has passed (#289): it is at least {@code runAtSeconds} past midnight on a
     * day after checkout in the branch's own time zone. Earliest checkout first.
     */
    @Query(nativeQuery = true, value = """
            SELECT b.booking_id FROM booking b
            JOIN quote q ON q.quote_id = b.quote_id
            JOIN room_inventory r ON r.room_id = q.room_id
            JOIN branch_info bi ON bi.branch_id = r.branch_id
            WHERE b.status = 'CONFIRMED'
              AND q.check_out_date < CAST((CAST(:now AS timestamptz) AT TIME ZONE bi.time_zone)
                                          - make_interval(secs => :runAtSeconds) AS date)
            ORDER BY q.check_out_date, b.booking_id
            LIMIT :limit""")
    List<UUID> findStaysToComplete(@Param("now") Instant now, @Param("runAtSeconds") int runAtSeconds,
                                   @Param("limit") int limit);
}
