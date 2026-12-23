package com.roomscanner.pp.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * Which country shard holds each of a customer's bookings (data model {@code CustomerBookingIndex}, global), so
 * listing a customer's bookings (PP-OP-08) reads only those shards.
 */
@Entity
@Table(schema = "global", name = "customer_booking_index")
@IdClass(CustomerBookingIndex.Key.class)
public class CustomerBookingIndex {

    @Id
    @Column(name = "customer_id", length = 120)
    private String customerId;

    @Id
    @Column(name = "booking_id")
    private UUID bookingId;

    @Column(name = "country", nullable = false, length = 2)
    private String country;

    protected CustomerBookingIndex() {
        // for JPA
    }

    public CustomerBookingIndex(String customerId, UUID bookingId, String country) {
        this.customerId = customerId;
        this.bookingId = bookingId;
        this.country = country;
    }

    public String getCustomerId() {
        return customerId;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public String getCountry() {
        return country;
    }

    /** Composite primary key. */
    public static class Key implements Serializable {

        private String customerId;
        private UUID bookingId;

        protected Key() {
            // for JPA
        }

        public Key(String customerId, UUID bookingId) {
            this.customerId = customerId;
            this.bookingId = bookingId;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(customerId, key.customerId)
                    && Objects.equals(bookingId, key.bookingId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(customerId, bookingId);
        }
    }
}
