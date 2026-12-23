package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.CustomerBookingIndex;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for {@code CustomerBookingIndex} ({@code global.customer_booking_index}). */
public interface CustomerBookingIndexRepository
        extends JpaRepository<CustomerBookingIndex, CustomerBookingIndex.Key> {
}
