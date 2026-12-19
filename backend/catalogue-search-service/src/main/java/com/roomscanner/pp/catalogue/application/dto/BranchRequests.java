package com.roomscanner.pp.catalogue.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;

/** Request bodies of the branch API. Validated by Bean Validation before they reach the RoomService. */
public final class BranchRequests {

    /** E.164 (02-shared-types): plus sign, country code, up to 15 digits in total. */
    static final String E164 = "^\\+[1-9]\\d{6,14}$";

    private BranchRequests() {
    }

    /** {@code POST /branches}. */
    public record Create(
            @NotBlank @Size(max = 150) String branchName,
            @Size(max = 2000) String description,
            @NotBlank @Size(max = 255) String addressLine,
            @NotBlank @Size(max = 100) String city,
            @NotBlank String country,
            @Pattern(regexp = E164, message = "must be an E.164 number, e.g. +84901234567") String branchPhone,
            LocalTime checkInTime,
            LocalTime checkOutTime) {
    }

    /**
     * {@code PATCH /branches/{id}?country=}: only the fields that are sent change. The country can't change,
     * because it decides the shard the branch lives in; to move a property to another country, create a new branch.
     */
    public record Update(
            @Size(min = 1, max = 150) String branchName,
            @Size(max = 2000) String description,
            @Size(min = 1, max = 255) String addressLine,
            @Size(min = 1, max = 100) String city,
            @Pattern(regexp = E164, message = "must be an E.164 number, e.g. +84901234567") String branchPhone,
            LocalTime checkInTime,
            LocalTime checkOutTime) {
    }
}
