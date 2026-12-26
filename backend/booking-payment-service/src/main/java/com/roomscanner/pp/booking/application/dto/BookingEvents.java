package com.roomscanner.pp.booking.application.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.EscrowReleaseStatus;
import com.roomscanner.pp.common.types.PaymentMode;
import com.roomscanner.pp.common.types.ReturnPaymentStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Booking events (#266): PP-OP-11 {@code BookingStatusEvent} for CP on {@code rs.booking.events.v1} (PP-04), and the
 * internal {@code pp.booking.events.v1} lifecycle event that catalogue-search uses to invalidate cached search
 * pages (#264).
 */
public final class BookingEvents {

    /** CP's booking event stream (PP-OP-11, key {@code bookingId}). */
    public static final String CP_TOPIC = "rs.booking.events.v1";
    /** PP-internal booking lifecycle topic (BE container diagram: created / cancelled, for cache invalidation). */
    public static final String INTERNAL_TOPIC = "pp.booking.events.v1";

    public static final String BOOKING_CREATED = "BOOKING_CREATED";
    public static final String BOOKING_CONFIRMED = "BOOKING_CONFIRMED";
    public static final String BOOKING_CANCELLED = "BOOKING_CANCELLED";
    public static final String BOOKING_COMPLETED = "BOOKING_COMPLETED";
    public static final String ESCROW_RELEASE_UPDATED = "ESCROW_RELEASE_UPDATED";
    public static final String RETURN_PAYMENT_UPDATED = "RETURN_PAYMENT_UPDATED";

    private BookingEvents() {
    }

    /**
     * PP-OP-11 payload. {@code booking} is the full current state, so CP never needs a follow-up call.
     * {@code emailData} is present for {@code BOOKING_CONFIRMED} and {@code BOOKING_CANCELLED}.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record StatusEvent(UUID eventId, String eventType, Instant occurredAt, int sequence, Summary booking,
                              EmailData emailData, String message) {
    }

    /**
     * 02-shared-types {@code BookingSummary}. {@code providerName} comes with the provider replica (#287); until
     * then it is absent.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Summary(UUID bookingId, String bookingCode, BookingStatus status, String customerId,
                          UUID providerId, UUID branchId, UUID roomId, String providerName, String branchName,
                          String roomName, LocalDate checkInDate, LocalDate checkOutDate, int quantity, int adults,
                          int children, BookingWorkflow.PriceBreakdown priceBreakdown, PaymentStatus payment,
                          BookingDecisions.Cancellation cancellation, Instant createdAt, Instant updatedAt) {
    }

    /** 02-shared-types {@code BookingPaymentStatus}: the fields booking holds so far. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PaymentStatus(PaymentMode mode, String orderId, String originalPaymentReference,
                                EscrowReleaseStatus escrowStatus, String releaseReference,
                                ReturnPaymentStatus returnPaymentStatus) {
    }

    /** PP-04 {@code emailData}: what CP's confirmation or cancellation email shows. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record EmailData(String bookingCode, String providerName, String branchName, String branchAddress,
                            String branchPhone, String roomName, LocalDate checkInDate, LocalDate checkOutDate,
                            @JsonFormat(pattern = "HH:mm") LocalTime checkInTime, int quantity, int adults,
                            int children, Money total) {
    }

    /**
     * {@code pp.booking.events.v1}: a booking took or gave back rooms in a city, so cached search pages for that
     * city may be stale (#264).
     */
    public record Lifecycle(UUID bookingId, String eventType, int sequence, Instant occurredAt, UUID providerId,
                            UUID branchId, UUID roomId, String country, String city, LocalDate checkInDate,
                            LocalDate checkOutDate, int quantity) {
    }
}
