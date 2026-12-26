package com.roomscanner.pp.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * An event waiting to be published, written in the same transaction as the booking change it reports (data model
 * {@code OutboxEvent}). {@code envelope} is the complete message, so every resend is identical.
 */
@Entity
@Table(name = "outbox_event")
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(name = "topic", nullable = false, length = 80)
    private String topic;

    @Column(name = "message_key", nullable = false, length = 80)
    private String messageKey;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "sequence", nullable = false)
    private int sequence;

    @Column(name = "envelope", nullable = false)
    private String envelope;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 500)
    private String lastError;

    protected OutboxEvent() {
        // for JPA
    }

    @SuppressWarnings("java:S107") // one row's columns
    public OutboxEvent(UUID eventId, String topic, String messageKey, String eventType, UUID bookingId, int sequence,
                       String envelope, Instant createdAt) {
        this.eventId = eventId;
        this.topic = topic;
        this.messageKey = messageKey;
        this.eventType = eventType;
        this.bookingId = bookingId;
        this.sequence = sequence;
        this.envelope = envelope;
        this.createdAt = createdAt;
    }

    public void published(Instant at) {
        publishedAt = at;
        attempts++;
        lastError = null;
    }

    public void failed(String error) {
        attempts++;
        lastError = error == null ? null : error.substring(0, Math.min(error.length(), 500));
    }

    public Long getId() {
        return id;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getTopic() {
        return topic;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public String getEventType() {
        return eventType;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public int getSequence() {
        return sequence;
    }

    public String getEnvelope() {
        return envelope;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public int getAttempts() {
        return attempts;
    }

    public String getLastError() {
        return lastError;
    }
}
