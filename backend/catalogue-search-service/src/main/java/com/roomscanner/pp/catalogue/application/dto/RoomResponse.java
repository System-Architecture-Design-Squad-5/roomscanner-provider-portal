package com.roomscanner.pp.catalogue.application.dto;

import com.roomscanner.pp.catalogue.domain.Amenity;
import com.roomscanner.pp.catalogue.domain.Room;
import com.roomscanner.pp.catalogue.domain.RoomType;
import com.roomscanner.pp.common.money.Money;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * What the room API returns to the provider: a DTO with the listing's own data (BE-M05), never the entity. Field
 * names and types follow the contract's {@code RoomDetail}. Availability comes from booking and images from #196,
 * so they aren't here.
 */
public record RoomResponse(
        UUID roomId,
        UUID branchId,
        String name,
        RoomType roomType,
        int maxOccupancy,
        int totalQuantity,
        Money pricePerNight,
        String description,
        BigDecimal sizeSqm,
        int bedCount,
        List<Amenity> amenities) {

    /** Call inside the shard's transaction: it reads the room's amenities. */
    public static RoomResponse of(Room r) {
        return new RoomResponse(
                r.getRoomId(),
                r.getBranchId(),
                r.getName(),
                r.getRoomType(),
                r.getMaxOccupancy(),
                r.getTotalQuantity(),
                Money.usd(r.getPricePerNightMinor()),
                r.getDescription(),
                r.getSizeSqm(),
                r.getBedCount(),
                List.copyOf(r.getAmenities()));
    }
}
