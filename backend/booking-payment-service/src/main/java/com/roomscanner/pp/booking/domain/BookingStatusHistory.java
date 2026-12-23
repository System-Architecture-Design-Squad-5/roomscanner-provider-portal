package com.roomscanner.pp.booking.domain;

import com.roomscanner.pp.common.types.BookingStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * One status change of a booking (data model {@code BookingStatusHistory}): who made it, why, and when. Rows are
 * only added, never changed.
 */
@Entity
@Table(name = "booking_status_history")
public class BookingStatusHistory {

    @Id
    @Column(name = "history_id")
    private UUID historyId;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 20)
    private BookingStatus toStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor", nullable = false, length = 20)
    private ActorType actor;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    protected BookingStatusHistory() {
        // for JPA
    }

    public BookingStatusHistory(UUID bookingId, BookingStatus toStatus, ActorType actor, String reason,
                                Instant changedAt) {
        this.historyId = UUID.randomUUID();
        this.bookingId = bookingId;
        this.toStatus = toStatus;
        this.actor = actor;
        this.reason = reason;
        this.changedAt = changedAt;
    }

    public UUID getHistoryId() {
        return historyId;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public BookingStatus getToStatus() {
        return toStatus;
    }

    public ActorType getActor() {
        return actor;
    }

    public String getReason() {
        return reason;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
