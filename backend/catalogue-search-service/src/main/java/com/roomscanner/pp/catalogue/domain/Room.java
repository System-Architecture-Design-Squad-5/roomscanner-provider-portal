package com.roomscanner.pp.catalogue.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A room listing: one kind of room in a branch, with how many of them there are (data model {@code Room},
 * PP-ROOM-S02). Stored in the shard of its branch's country. Table created by
 * {@code db/migration/shard/V3__rooms.sql}. The owner is the branch's provider.
 */
@Entity
@Table(name = "room")
public class Room {

    @Id
    @Column(name = "room_id")
    private UUID roomId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    /** Shard key, the same as the branch's country. */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country", nullable = false, length = 2)
    private String country;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "room_type", nullable = false, length = 20)
    private RoomType roomType;

    @Column(name = "max_occupancy", nullable = false)
    private int maxOccupancy;

    @Column(name = "total_quantity", nullable = false)
    private int totalQuantity;

    @Column(name = "price_per_night_minor", nullable = false)
    private long pricePerNightMinor;

    @Column(name = "description", nullable = false, length = 2000)
    private String description;

    @Column(name = "size_sqm", precision = 6, scale = 1)
    private BigDecimal sizeSqm;

    @Column(name = "bed_count", nullable = false)
    private int bedCount;

    /** Table {@code room_amenity}. Loaded when needed, inside the shard's transaction. */
    @ElementCollection
    @CollectionTable(name = "room_amenity", joinColumns = @JoinColumn(name = "room_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "amenity", nullable = false, length = 30)
    private Set<Amenity> amenities = new HashSet<>();

    protected Room() {
        // for JPA
    }

    public Room(UUID roomId, UUID branchId, String country) {
        this.roomId = roomId;
        this.branchId = branchId;
        this.country = country;
    }

    public UUID getRoomId() {
        return roomId;
    }

    public UUID getBranchId() {
        return branchId;
    }

    public String getCountry() {
        return country;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public void setRoomType(RoomType roomType) {
        this.roomType = roomType;
    }

    public int getMaxOccupancy() {
        return maxOccupancy;
    }

    public void setMaxOccupancy(int maxOccupancy) {
        this.maxOccupancy = maxOccupancy;
    }

    public int getTotalQuantity() {
        return totalQuantity;
    }

    public void setTotalQuantity(int totalQuantity) {
        this.totalQuantity = totalQuantity;
    }

    public long getPricePerNightMinor() {
        return pricePerNightMinor;
    }

    public void setPricePerNightMinor(long pricePerNightMinor) {
        this.pricePerNightMinor = pricePerNightMinor;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getSizeSqm() {
        return sizeSqm;
    }

    public void setSizeSqm(BigDecimal sizeSqm) {
        this.sizeSqm = sizeSqm;
    }

    public int getBedCount() {
        return bedCount;
    }

    public void setBedCount(int bedCount) {
        this.bedCount = bedCount;
    }

    /** The room's amenities, in the contract's order. */
    public Set<Amenity> getAmenities() {
        return amenities.isEmpty() ? EnumSet.noneOf(Amenity.class) : EnumSet.copyOf(amenities);
    }

    /** Replaces the whole list (PP-ROOM-M01: add and remove by sending the new list). */
    public void setAmenities(Collection<Amenity> newAmenities) {
        amenities.clear();
        amenities.addAll(newAmenities);
    }
}
