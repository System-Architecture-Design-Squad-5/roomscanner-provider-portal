package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.BookingStatusHistory;
import com.roomscanner.pp.common.types.BookingStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for {@code BookingStatusHistory}, in the shard set in {@code ShardContext} by the caller. */
public interface BookingStatusHistoryRepository extends JpaRepository<BookingStatusHistory, UUID> {

    /** The booking's statuses, oldest first. */
    List<BookingStatusHistory> findByBookingIdOrderByChangedAtAsc(UUID bookingId);

    /** The latest change to {@code toStatus}, e.g. the cancellation of a cancelled booking. */
    Optional<BookingStatusHistory> findFirstByBookingIdAndToStatusOrderByChangedAtDesc(UUID bookingId,
                                                                                       BookingStatus toStatus);
}
