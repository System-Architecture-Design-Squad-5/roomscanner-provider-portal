package com.roomscanner.pp.booking.domain;

import com.roomscanner.pp.common.types.DiscountType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * The Premium discount a quote applied, as it was at quote time (data model {@code AppliedDiscount}, D-06). A later
 * change to the discount package doesn't change it.
 */
@Entity
@Table(name = "applied_discount")
public class AppliedDiscount {

    @Id
    @Column(name = "quote_id")
    private UUID quoteId;

    @Column(name = "discount_package_id", nullable = false)
    private UUID discountPackageId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private DiscountType type;

    @Column(name = "value", nullable = false)
    private int value;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    protected AppliedDiscount() {
        // for JPA
    }

    public AppliedDiscount(UUID quoteId, UUID discountPackageId, String name, DiscountType type, int value,
                           long amountMinor) {
        this.quoteId = quoteId;
        this.discountPackageId = discountPackageId;
        this.name = name;
        this.type = type;
        this.value = value;
        this.amountMinor = amountMinor;
    }

    public UUID getQuoteId() {
        return quoteId;
    }

    public UUID getDiscountPackageId() {
        return discountPackageId;
    }

    public String getName() {
        return name;
    }

    public DiscountType getType() {
        return type;
    }

    public int getValue() {
        return value;
    }

    public long getAmountMinor() {
        return amountMinor;
    }
}
