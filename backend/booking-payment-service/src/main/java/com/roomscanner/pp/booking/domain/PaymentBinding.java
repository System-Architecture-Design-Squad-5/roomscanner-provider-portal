package com.roomscanner.pp.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Binds a CP order, gateway payment or charge to the one quote it paid for (data model {@code PaymentBinding},
 * global). The primary key makes a second binding of the same value fail, across both country shards.
 */
@Entity
@Table(schema = "global", name = "payment_binding")
@IdClass(PaymentBinding.Key.class)
public class PaymentBinding {

    /** What is bound. */
    public enum Type { ORDER, PAYMENT, CHARGE }

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "binding_type", length = 10)
    private Type bindingType;

    @Id
    @Column(name = "binding_value", length = 160)
    private String bindingValue;

    @Column(name = "quote_id", nullable = false)
    private UUID quoteId;

    @Column(name = "country", nullable = false, length = 2)
    private String country;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PaymentBinding() {
        // for JPA
    }

    public PaymentBinding(Type bindingType, String bindingValue, UUID quoteId, String country, Instant createdAt) {
        this.bindingType = bindingType;
        this.bindingValue = bindingValue;
        this.quoteId = quoteId;
        this.country = country;
        this.createdAt = createdAt;
    }

    public Type getBindingType() {
        return bindingType;
    }

    public String getBindingValue() {
        return bindingValue;
    }

    public UUID getQuoteId() {
        return quoteId;
    }

    public String getCountry() {
        return country;
    }

    /** Composite primary key. */
    public static class Key implements Serializable {

        private Type bindingType;
        private String bindingValue;

        protected Key() {
            // for JPA
        }

        public Key(Type bindingType, String bindingValue) {
            this.bindingType = bindingType;
            this.bindingValue = bindingValue;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && bindingType == key.bindingType
                    && Objects.equals(bindingValue, key.bindingValue);
        }

        @Override
        public int hashCode() {
            return Objects.hash(bindingType, bindingValue);
        }
    }
}
