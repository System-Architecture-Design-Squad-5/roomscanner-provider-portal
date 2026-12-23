package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.Booking;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for {@code Booking}, in the shard set in {@code ShardContext} by the caller. */
public interface BookingRepository extends JpaRepository<Booking, UUID> {

    /** The booking made from this quote, if any (one at most). */
    Optional<Booking> findByQuoteId(UUID quoteId);

    boolean existsByBookingCode(String bookingCode);
}
