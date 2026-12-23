package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.Booking;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Data access for {@code Booking}, in the shard set in {@code ShardContext} by the caller. */
public interface BookingRepository extends JpaRepository<Booking, UUID> {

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
}
