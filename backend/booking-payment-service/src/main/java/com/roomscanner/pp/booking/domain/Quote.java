package com.roomscanner.pp.booking.domain;

import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import com.roomscanner.pp.common.types.PaymentMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * A price quote and the 15-minute hold it places (data model {@code Quote}, PP-OP-05). It keeps the exact request
 * and price, so a booking can be checked against it (PP-OP-06) and a replay returns it unchanged. The status only
 * changes through {@code QuoteRepository.leaveActive}, so a hold is released or consumed once.
 */
@Entity
@Table(name = "quote")
public class Quote {

    @Id
    @Column(name = "quote_id")
    private UUID quoteId;

    @Column(name = "customer_id", nullable = false, length = 120)
    private String customerId;

    @Column(name = "source_platform", nullable = false, length = 32)
    private String sourcePlatform;

    @Column(name = "room_id", nullable = false)
    private UUID roomId;

    @Column(name = "country", nullable = false, length = 2)
    private String country;

    @Column(name = "check_in_date", nullable = false)
    private LocalDate checkInDate;

    @Column(name = "check_out_date", nullable = false)
    private LocalDate checkOutDate;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "adults", nullable = false)
    private int adults;

    @Column(name = "children", nullable = false)
    private int children;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 10)
    private PaymentMode paymentMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "membership_tier", nullable = false, length = 10)
    private MembershipTier membershipTier;

    @Enumerated(EnumType.STRING)
    @Column(name = "membership_status", nullable = false, length = 10)
    private MembershipStatus membershipStatus;

    @Column(name = "membership_valid_until")
    private Instant membershipValidUntil;

    @Column(name = "unit_price_per_night_minor", nullable = false)
    private long unitPricePerNightMinor;

    @Column(name = "payee_account_id", length = 64)
    private String payeeAccountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    private QuoteStatus status;

    @Column(name = "hold_expires_at", nullable = false)
    private Instant holdExpiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Quote() {
        // for JPA
    }

    /** A new quote whose hold is active until {@code holdExpiresAt}. */
    @SuppressWarnings("java:S107") // mirrors the contract's quote fields
    public Quote(UUID quoteId, String customerId, String sourcePlatform, UUID roomId, String country,
                 LocalDate checkInDate, LocalDate checkOutDate, int quantity, int adults, int children,
                 PaymentMode paymentMode, MembershipTier membershipTier, MembershipStatus membershipStatus,
                 Instant membershipValidUntil, long unitPricePerNightMinor, String payeeAccountId,
                 Instant createdAt, Instant holdExpiresAt) {
        this.quoteId = quoteId;
        this.customerId = customerId;
        this.sourcePlatform = sourcePlatform;
        this.roomId = roomId;
        this.country = country;
        this.checkInDate = checkInDate;
        this.checkOutDate = checkOutDate;
        this.quantity = quantity;
        this.adults = adults;
        this.children = children;
        this.paymentMode = paymentMode;
        this.membershipTier = membershipTier;
        this.membershipStatus = membershipStatus;
        this.membershipValidUntil = membershipValidUntil;
        this.unitPricePerNightMinor = unitPricePerNightMinor;
        this.payeeAccountId = payeeAccountId;
        this.status = QuoteStatus.ACTIVE;
        this.createdAt = createdAt;
        this.holdExpiresAt = holdExpiresAt;
    }

    /** Nights of the stay: check-in night up to, not including, the check-out date. */
    public int nights() {
        return (int) ChronoUnit.DAYS.between(checkInDate, checkOutDate);
    }

    /** Unit price × nights × rooms, before any discount. */
    public long subtotalMinor() {
        return Math.multiplyExact(Math.multiplyExact(unitPricePerNightMinor, nights()), quantity);
    }

    public UUID getQuoteId() {
        return quoteId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getSourcePlatform() {
        return sourcePlatform;
    }

    public UUID getRoomId() {
        return roomId;
    }

    public String getCountry() {
        return country;
    }

    public LocalDate getCheckInDate() {
        return checkInDate;
    }

    public LocalDate getCheckOutDate() {
        return checkOutDate;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getAdults() {
        return adults;
    }

    public int getChildren() {
        return children;
    }

    public PaymentMode getPaymentMode() {
        return paymentMode;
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

    public long getUnitPricePerNightMinor() {
        return unitPricePerNightMinor;
    }

    public String getPayeeAccountId() {
        return payeeAccountId;
    }

    public QuoteStatus getStatus() {
        return status;
    }

    public Instant getHoldExpiresAt() {
        return holdExpiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
