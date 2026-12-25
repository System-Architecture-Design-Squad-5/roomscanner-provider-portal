package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.common.types.BookingStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The receptionist's workflow list queries (#198), in the shard set in {@code ShardContext} by the caller. A
 * booking belongs to the provider that owns the branch of its quote's room.
 */
public interface BookingWorkflowQueries {

    /**
     * The provider's bookings, newest first ({@code createdAt}, then {@code bookingId}, both descending), at most
     * {@code limit}.
     *
     * @param branchId     only this branch, or all the provider's branches if null
     * @param archived     the archived view, or the active workflow
     * @param status       only this status, or any if null
     * @param afterCreated with {@code afterId}: only bookings that sort after this one (the cursor), or null
     */
    List<BookingWorkflowRow> findWorkflowPage(UUID providerId, UUID branchId, boolean archived, BookingStatus status,
                                              Instant afterCreated, UUID afterId, int limit);

    /** How many of the provider's active-workflow bookings have each status. */
    Map<BookingStatus, Long> countActiveByStatus(UUID providerId, UUID branchId);

    /** How many of the provider's bookings are archived. */
    long countArchived(UUID providerId, UUID branchId);

    /** Which of these bookings are the provider's, with their status and whether they are already archived. */
    List<OwnedBooking> findOwned(UUID providerId, Collection<UUID> bookingIds);

    /** A booking of the provider's, as the archive selection checks it. */
    record OwnedBooking(UUID bookingId, BookingStatus status, boolean archived) {
    }
}
