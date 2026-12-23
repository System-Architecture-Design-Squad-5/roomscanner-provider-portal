package com.roomscanner.pp.catalogue.application.dto;

import com.roomscanner.pp.catalogue.domain.Amenity;
import com.roomscanner.pp.catalogue.domain.RoomType;
import com.roomscanner.pp.common.money.Money;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Request bodies of the room API. Validated by Bean Validation before they reach the RoomService. {@code roomType}
 * and {@code amenities} only accept the contract's values, so an unknown value is a 400 (PP-ROOM-M01).
 */
public final class RoomRequests {

    private RoomRequests() {
    }

    /** {@code POST /branches/{branchId}/rooms?country=}. The branch and its country come from the URL. */
    public record Create(
            @NotBlank @Size(max = 150) String name,
            @NotNull RoomType roomType,
            @NotNull @Min(1) Integer maxOccupancy,
            @NotNull @Min(1) Integer totalQuantity,
            @NotNull Money pricePerNight,
            @NotBlank @Size(max = 2000) String description,
            @DecimalMin(value = "0.1") @Digits(integer = 5, fraction = 1) BigDecimal sizeSqm,
            @NotNull @Min(1) Integer bedCount,
            List<@NotNull Amenity> amenities) {
    }

    /**
     * {@code PATCH /rooms/{roomId}?country=}: only the fields that are sent change. {@code amenities} replaces the
     * whole list; send {@code []} to remove them all. A room can't move to another branch.
     */
    public record Update(
            @Size(min = 1, max = 150) String name,
            RoomType roomType,
            @Min(1) Integer maxOccupancy,
            @Min(1) Integer totalQuantity,
            Money pricePerNight,
            @Size(min = 1, max = 2000) String description,
            @DecimalMin(value = "0.1") @Digits(integer = 5, fraction = 1) BigDecimal sizeSqm,
            @Min(1) Integer bedCount,
            List<@NotNull Amenity> amenities) {
    }
}
