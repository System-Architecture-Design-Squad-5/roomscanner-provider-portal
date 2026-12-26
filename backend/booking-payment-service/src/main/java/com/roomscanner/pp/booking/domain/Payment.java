package com.roomscanner.pp.booking.domain;

import com.roomscanner.pp.common.types.EscrowReleaseStatus;
import com.roomscanner.pp.common.types.PaymentGateway;
import com.roomscanner.pp.common.types.ReturnPaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * The CP order and gateway payment a booking was paid with (data model {@code Payment}), keyed by the quote: each
 * quote has at most one payment. The payment tasks add release, refund and payout state.
 */
@Entity
@Table(name = "payment")
public class Payment {

    @Id
    @Column(name = "quote_id")
    private UUID quoteId;

    @Column(name = "country", nullable = false, length = 2)
    private String country;

    @Enumerated(EnumType.STRING)
    @Column(name = "gateway", nullable = false, length = 20)
    private PaymentGateway gateway;

    @Column(name = "order_id", nullable = false, length = 120)
    private String orderId;

    @Column(name = "payment_reference", length = 120)
    private String paymentReference;

    @Column(name = "charge_reference", length = 120)
    private String chargeReference;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "escrow_status", length = 20)
    private EscrowReleaseStatus escrowStatus;

    @Column(name = "release_reference", length = 120)
    private String releaseReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_payment_status", nullable = false, length = 20)
    private ReturnPaymentStatus returnPaymentStatus;

    protected Payment() {
        // for JPA
    }

    /** The payment of a new booking: held in escrow for ESCROW, nothing to return yet. */
    @SuppressWarnings("java:S107") // mirrors the contract's PaymentInfo
    public static Payment received(UUID quoteId, String country, PaymentGateway gateway, String orderId,
                                   String paymentReference, String chargeReference, long amountMinor,
                                   Instant paidAt, boolean escrow) {
        Payment payment = new Payment();
        payment.quoteId = quoteId;
        payment.country = country;
        payment.gateway = gateway;
        payment.orderId = orderId;
        payment.paymentReference = paymentReference;
        payment.chargeReference = chargeReference;
        payment.amountMinor = amountMinor;
        payment.paidAt = paidAt;
        payment.escrowStatus = escrow ? EscrowReleaseStatus.HELD : null;
        payment.returnPaymentStatus = ReturnPaymentStatus.NOT_REQUIRED;
        return payment;
    }

    /** Approval: escrowed money waits for the transfer to the provider (PP-05 step 3, #207). */
    public void approved() {
        if (escrowStatus == EscrowReleaseStatus.HELD) {
            escrowStatus = EscrowReleaseStatus.RELEASE_PENDING;
        }
    }

    /**
     * What the escrow transfer attempt after approval found (PP-05 step 3): {@code RELEASED} with the Stripe
     * transfer, {@code RELEASE_FAILED}, or still {@code RELEASE_PENDING}. Only changes a release that is pending.
     */
    public void releaseObserved(EscrowReleaseStatus observed, String transferReference) {
        if (escrowStatus == EscrowReleaseStatus.RELEASE_PENDING && observed != null) {
            escrowStatus = observed;
            if (transferReference != null) {
                releaseReference = transferReference;
            }
        }
    }

    /**
     * Cancellation: real money must go back to the customer (D-08), so the return is pending until the refund or
     * payout task (#243) records its outcome. A simulated payment has nothing to return.
     */
    public void cancelled() {
        if (gateway != PaymentGateway.NONE) {
            returnPaymentStatus = ReturnPaymentStatus.PENDING;
        }
    }

    public UUID getQuoteId() {
        return quoteId;
    }

    public String getCountry() {
        return country;
    }

    public PaymentGateway getGateway() {
        return gateway;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public String getChargeReference() {
        return chargeReference;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public EscrowReleaseStatus getEscrowStatus() {
        return escrowStatus;
    }

    public String getReleaseReference() {
        return releaseReference;
    }

    public ReturnPaymentStatus getReturnPaymentStatus() {
        return returnPaymentStatus;
    }
}
