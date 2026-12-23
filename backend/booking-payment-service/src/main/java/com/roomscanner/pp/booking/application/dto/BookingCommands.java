package com.roomscanner.pp.booking.application.dto;

import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.PaymentGateway;
import com.roomscanner.pp.common.types.PaymentMode;
import com.roomscanner.pp.common.types.PaymentState;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Input and output of {@code BookingService.createBooking} (PP-OP-06 CreateBooking). */
public final class BookingCommands {

    private BookingCommands() {
    }

    /**
     * Create a booking from a quote: the {@code CREATE_BOOKING} payload. The Kafka handler (#205) has already run the
     * envelope and idempotency-key checks, and #206 checks the payment with the gateway.
     *
     * @param sourcePlatform who sent it, e.g. {@code CP}; scopes the CP order ID
     * @param specialRequest optional, at most 500 characters
     */
    @SuppressWarnings("java:S107") // mirrors the contract's CREATE_BOOKING payload
    public record Create(String sourcePlatform, UUID quoteId, Customer customer, QuoteHolds.Membership membership,
                         UUID roomId, LocalDate checkInDate, LocalDate checkOutDate, int quantity, int adults,
                         int children, Payment payment, String specialRequest) {
    }

    /** {@code CustomerSnapshot}: only the fields PP needs (no passport or birthday, BE-M05). */
    public record Customer(String customerId, String email, String phone, String countryOfResidence) {
    }

    /** {@code PaymentInfo}: the CP order and the gateway payment that paid for the quote. */
    public record Payment(PaymentMode mode, PaymentGateway gateway, String orderId, String paymentReference,
                          String chargeReference, PaymentState state, Money amount, Instant paidAt) {
    }

    /**
     * The committed booking, with what the {@code CREATE_BOOKING_RESULT} reply needs.
     *
     * @param price          the quote's price, which the customer paid
     * @param reviewableFrom = {@code checkInDate} (D-10)
     * @param replayed       {@code true} when this request had already created the booking: it is returned
     *                       unchanged and nothing else happened
     */
    @SuppressWarnings("java:S107") // mirrors the contract's BookingSummary
    public record Created(UUID bookingId, String bookingCode, BookingStatus status, String customerId,
                          UUID providerId, UUID branchId, UUID roomId, String branchName, String branchPhone,
                          String roomName, LocalDate checkInDate, LocalDate checkOutDate, int quantity, int adults,
                          int children, QuoteHolds.Held price, PaymentMode paymentMode, String orderId,
                          String paymentReference, LocalDate reviewableFrom, Instant createdAt, Instant updatedAt,
                          boolean replayed) {
    }
}
