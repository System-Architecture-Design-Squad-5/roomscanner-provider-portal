package com.roomscanner.pp.catalogue.branch;

import java.time.LocalTime;
import java.util.UUID;

/**
 * What the branch API returns (BE-M05: a DTO, never the entity). {@code location} uses the contract's
 * {@code Location} shape (api-contract/common/02-shared-types.md §2).
 */
public record BranchResponse(
        UUID branchId,
        UUID providerId,
        String branchName,
        String description,
        Location location,
        String branchPhone,
        LocalTime checkInTime,
        LocalTime checkOutTime,
        boolean archived) {

    public record Location(String addressLine, String city, String country, String timeZone) {
    }

    static BranchResponse of(Branch b) {
        return new BranchResponse(
                b.getBranchId(),
                b.getProviderId(),
                b.getBranchName(),
                b.getDescription(),
                new Location(b.getAddressLine(), b.getCity(), b.getCountry(), b.getTimeZone()),
                b.getBranchPhone(),
                b.getCheckInTime(),
                b.getCheckOutTime(),
                b.isArchived());
    }
}
