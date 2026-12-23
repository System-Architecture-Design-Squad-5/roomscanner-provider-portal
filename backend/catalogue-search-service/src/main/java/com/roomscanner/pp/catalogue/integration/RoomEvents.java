package com.roomscanner.pp.catalogue.integration;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.roomscanner.pp.catalogue.domain.Amenity;
import com.roomscanner.pp.catalogue.domain.Branch;
import com.roomscanner.pp.catalogue.domain.Room;
import com.roomscanner.pp.catalogue.domain.RoomType;
import com.roomscanner.pp.common.money.Money;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Payloads of the internal {@code pp.room.events.v1} topic. Each event carries the whole current state of the branch
 * or room, so a consumer simply replaces its copy: handling the same event twice changes nothing.
 */
public final class RoomEvents {

    public static final String TOPIC = "pp.room.events.v1";

    public static final String BRANCH_CREATED = "BRANCH_CREATED";
    public static final String BRANCH_UPDATED = "BRANCH_UPDATED";
    public static final String ROOM_CREATED = "ROOM_CREATED";
    public static final String ROOM_UPDATED = "ROOM_UPDATED";

    private RoomEvents() {
    }

    /** {@code BRANCH_CREATED} / {@code BRANCH_UPDATED}. Times are {@code HH:mm} local time. */
    public record BranchPayload(
            UUID branchId,
            UUID providerId,
            String branchName,
            String addressLine,
            String city,
            String country,
            String timeZone,
            String branchPhone,
            @JsonFormat(pattern = "HH:mm") LocalTime checkInTime,
            @JsonFormat(pattern = "HH:mm") LocalTime checkOutTime) {

        public static BranchPayload of(Branch b) {
            return new BranchPayload(b.getBranchId(), b.getProviderId(), b.getBranchName(), b.getAddressLine(),
                    b.getCity(), b.getCountry(), b.getTimeZone(), b.getBranchPhone(), b.getCheckInTime(),
                    b.getCheckOutTime());
        }
    }

    /** {@code ROOM_CREATED} / {@code ROOM_UPDATED}. {@code country} tells consumers which shard to use. */
    public record RoomPayload(
            UUID roomId,
            UUID branchId,
            UUID providerId,
            String country,
            String name,
            RoomType roomType,
            int maxOccupancy,
            int totalQuantity,
            Money pricePerNight,
            List<Amenity> amenities) {

        /** Call inside the shard's transaction: it reads the room's amenities. */
        public static RoomPayload of(Room r, UUID providerId) {
            return new RoomPayload(r.getRoomId(), r.getBranchId(), providerId, r.getCountry(), r.getName(),
                    r.getRoomType(), r.getMaxOccupancy(), r.getTotalQuantity(), Money.usd(r.getPricePerNightMinor()),
                    List.copyOf(r.getAmenities()));
        }
    }
}
