package com.roomscanner.pp.catalogue.application.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.roomscanner.pp.catalogue.domain.Branch;
import java.time.LocalTime;
import java.util.UUID;

/**
 * What the branch API returns: a DTO with only what the branch screens need (BE-M05), never the entity.
 * {@code location} uses the contract's {@code Location} shape (api-contract/common/02-shared-types.md §2), and the
 * check-in and check-out times are {@code HH:mm} local time, as in the contract's {@code RoomDetail}.
 */
public record BranchResponse(
        UUID branchId,
        String branchName,
        String description,
        Location location,
        String branchPhone,
        @JsonFormat(pattern = "HH:mm") LocalTime checkInTime,
        @JsonFormat(pattern = "HH:mm") LocalTime checkOutTime) {

    public record Location(String addressLine, String city, String country, String timeZone) {
    }

    public static BranchResponse of(Branch b) {
        return new BranchResponse(
                b.getBranchId(),
                b.getBranchName(),
                b.getDescription(),
                new Location(b.getAddressLine(), b.getCity(), b.getCountry(), b.getTimeZone()),
                b.getBranchPhone(),
                b.getCheckInTime(),
                b.getCheckOutTime());
    }
}
