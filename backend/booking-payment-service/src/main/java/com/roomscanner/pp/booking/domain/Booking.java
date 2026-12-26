package com.roomscanner.pp.booking.domain;

import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * A reservation (data model {@code Booking}, the primary resource): created from one quote, which holds the room,
 * dates, guests and price. This row adds who booked, with which membership, and where the booking is in its
 * lifecycle.
 */
@Entity
@Table(name = "booking")
public class Booking {

    @Id
    @Column(name = "booking_id")
    private UUID bookingId;

    @Column(name = "booking_code", nullable = false, unique = true, length = 16)
    private String bookingCode;

    @Column(name = "quote_id", nullable = false, unique = true)
    private UUID quoteId;

    @Column(name = "country", nullable = false, length = 2)
    private String country;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "customer_email", nullable = false, length = 254)
    private String customerEmail;

    @Column(name = "customer_phone", nullable = false, length = 16)
    private String customerPhone;

    @Column(name = "customer_country", nullable = false, length = 2)
    private String customerCountry;

    @Enumerated(EnumType.STRING)
    @Column(name = "membership_tier", nullable = false, length = 10)
    private MembershipTier membershipTier;

    @Enumerated(EnumType.STRING)
    @Column(name = "membership_status", nullable = false, length = 10)
    private MembershipStatus membershipStatus;

    @Column(name = "membership_valid_until")
    private Instant membershipValidUntil;

    @Column(name = "special_request", length = 500)
    private String specialRequest;

    @Column(name = "archived_from_workflow", nullable = false)
    private boolean archivedFromWorkflow;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Booking() {
        // for JPA
    }

    /** A new booking waiting for the receptionist ({@code PENDING_APPROVAL}). */
    @SuppressWarnings("java:S107") // mirrors the contract's booking fields
    public static Booking pendingApproval(UUID bookingId, String bookingCode, UUID quoteId, String country,
                                          String customerEmail, String customerPhone, String customerCountry,
                                          MembershipTier membershipTier, MembershipStatus membershipStatus,
                                          Instant membershipValidUntil, String specialRequest, Instant now) {
        Booking booking = new Booking();
        booking.bookingId = bookingId;
        booking.bookingCode = bookingCode;
        booking.quoteId = quoteId;
        booking.country = country;
        booking.status = BookingStatus.PENDING_APPROVAL;
        booking.customerEmail = customerEmail;
        booking.customerPhone = customerPhone;
        booking.customerCountry = customerCountry;
        booking.membershipTier = membershipTier;
        booking.membershipStatus = membershipStatus;
        booking.membershipValidUntil = membershipValidUntil;
        booking.specialRequest = specialRequest;
        booking.createdAt = now;
        booking.updatedAt = now;
        return booking;
    }

    /** The receptionist approved it: {@code PENDING_APPROVAL → CONFIRMED}. */
    public void confirm(Instant now) {
        moveTo(BookingStatus.CONFIRMED, BookingStatus.PENDING_APPROVAL, now);
    }

    /** Cancelled by the customer or the receptionist (D-08): {@code PENDING_APPROVAL or CONFIRMED → CANCELLED}. */
    public void cancel(Instant now) {
        moveTo(BookingStatus.CANCELLED, null, now);
    }

    /** The stay is over (#289): {@code CONFIRMED → COMPLETED}. */
    public void complete(Instant now) {
        moveTo(BookingStatus.COMPLETED, BookingStatus.CONFIRMED, now);
    }

    /** Whether it can still be approved or cancelled: {@code CANCELLED} and {@code COMPLETED} are final. */
    public boolean isOpen() {
        return status == BookingStatus.PENDING_APPROVAL || status == BookingStatus.CONFIRMED;
    }

    private void moveTo(BookingStatus to, BookingStatus onlyFrom, Instant now) {
        if (!isOpen() || (onlyFrom != null && status != onlyFrom)) {
            throw new IllegalStateException("A " + status + " booking can't become " + to);
        }
        status = to;
        updatedAt = now;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public String getBookingCode() {
        return bookingCode;
    }

    public UUID getQuoteId() {
        return quoteId;
    }

    public String getCountry() {
        return country;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public String getCustomerCountry() {
        return customerCountry;
    }

    public MembershipTier getMembershipTier() {
        return membershipTier;
    }

    public MembershipStatus getMembershipStatus() {
        return membershipStatus;
    }

    public Instant getMembershipValidUntil() {
        return membershipValidUntil;
    }

    public String getSpecialRequest() {
        return specialRequest;
    }

    public boolean isArchivedFromWorkflow() {
        return archivedFromWorkflow;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
