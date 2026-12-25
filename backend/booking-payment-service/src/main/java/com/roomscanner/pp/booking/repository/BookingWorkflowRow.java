package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.Booking;
import com.roomscanner.pp.booking.domain.Payment;
import com.roomscanner.pp.booking.domain.Quote;
import java.util.UUID;

/** One booking of a receptionist's workflow list, with what the row shows of its quote, payment, room and branch. */
public record BookingWorkflowRow(Booking booking, Quote quote, Payment payment, String roomName, UUID branchId,
                                 String branchName) {
}
