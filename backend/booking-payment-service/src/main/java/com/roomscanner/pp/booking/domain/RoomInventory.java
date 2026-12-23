package com.roomscanner.pp.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * booking's copy of a catalogue room listing (data model {@code RoomInventory}): how many rooms there are, how many
 * guests fit and the base price, which availability, holds and quotes need. Written only from
 * {@code pp.room.events.v1}.
 */
@Entity
@Table(name = "room_inventory")
public class RoomInventory {

    @Id
    @Column(name = "room_id")
    private UUID roomId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "room_name", nullable = false, length = 150)
    private String roomName;

    @Column(name = "price_per_night_minor", nullable = false)
    private long pricePerNightMinor;

    @Column(name = "total_quantity", nullable = false)
    private int totalQuantity;

    @Column(name = "max_occupancy", nullable = false)
    private int maxOccupancy;

    @Column(name = "archived", nullable = false)
    private boolean archived;

    protected RoomInventory() {
        // for JPA
    }

    public RoomInventory(UUID roomId) {
        this.roomId = roomId;
    }

    /** Replaces every field with catalogue's current state. */
    public void copyFrom(UUID branchId, String roomName, long pricePerNightMinor, int totalQuantity,
                         int maxOccupancy, boolean archived) {
        this.branchId = branchId;
        this.roomName = roomName;
        this.pricePerNightMinor = pricePerNightMinor;
        this.totalQuantity = totalQuantity;
        this.maxOccupancy = maxOccupancy;
        this.archived = archived;
    }

    public UUID getRoomId() {
        return roomId;
    }

    public UUID getBranchId() {
        return branchId;
    }

    public String getRoomName() {
        return roomName;
    }

    public long getPricePerNightMinor() {
        return pricePerNightMinor;
    }

    public int getTotalQuantity() {
        return totalQuantity;
    }

    public int getMaxOccupancy() {
        return maxOccupancy;
    }

    public boolean isArchived() {
        return archived;
    }
}
