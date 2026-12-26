package com.roomscanner.pp.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * How many rooms of one listing are reserved and held on one night (data model {@code RoomNightInventory}). Holds
 * add to {@code heldQuantity}; bookings (#202) move rooms from held to {@code reservedQuantity}.
 */
@Entity
@Table(name = "room_night_inventory")
@IdClass(RoomNightInventory.Key.class)
public class RoomNightInventory {

    @Id
    @Column(name = "room_id")
    private UUID roomId;

    @Id
    @Column(name = "stay_date")
    private LocalDate stayDate;

    @Column(name = "country", nullable = false, length = 2)
    private String country;

    @Column(name = "reserved_quantity", nullable = false)
    private int reservedQuantity;

    @Column(name = "held_quantity", nullable = false)
    private int heldQuantity;

    protected RoomNightInventory() {
        // for JPA
    }

    public UUID getRoomId() {
        return roomId;
    }

    public LocalDate getStayDate() {
        return stayDate;
    }

    public String getCountry() {
        return country;
    }

    public int getReservedQuantity() {
        return reservedQuantity;
    }

    public int getHeldQuantity() {
        return heldQuantity;
    }

    /** Rooms taken on this night by bookings and active holds together. */
    public int takenQuantity() {
        return reservedQuantity + heldQuantity;
    }

    /** Composite primary key: one row per room and night. */
    public static class Key implements Serializable {

        private UUID roomId;
        private LocalDate stayDate;

        protected Key() {
            // for JPA
        }

        public Key(UUID roomId, LocalDate stayDate) {
            this.roomId = roomId;
            this.stayDate = stayDate;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(roomId, key.roomId)
                    && Objects.equals(stayDate, key.stayDate);
        }

        @Override
        public int hashCode() {
            return Objects.hash(roomId, stayDate);
        }
    }
}
