package com.roomscanner.pp.booking.application.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.roomscanner.pp.common.money.Money;
import java.time.LocalTime;
import java.util.UUID;

/**
 * What booking reads from catalogue's {@code pp.room.events.v1} payloads. Fields booking doesn't need (room type,
 * amenities) are ignored, so catalogue can add fields without breaking this service.
 */
public final class CatalogueEvents {

    private CatalogueEvents() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Branch(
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
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Room(
            UUID roomId,
            UUID branchId,
            String country,
            String name,
            int maxOccupancy,
            int totalQuantity,
            Money pricePerNight) {
    }
}
