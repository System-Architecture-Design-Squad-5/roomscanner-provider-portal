package com.roomscanner.pp.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * booking's copy of a catalogue branch (data model {@code BranchInfo}): who owns it and its local time zone and
 * check-in/out times, which quotes and stays need. Written only from {@code pp.room.events.v1}.
 */
@Entity
@Table(name = "branch_info")
public class BranchInfo {

    @Id
    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "provider_id", nullable = false)
    private UUID providerId;

    @Column(name = "branch_name", nullable = false, length = 150)
    private String branchName;

    @Column(name = "address_line", nullable = false, length = 255)
    private String addressLine;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country", nullable = false, length = 2)
    private String country;

    @Column(name = "time_zone", nullable = false, length = 40)
    private String timeZone;

    @Column(name = "branch_phone", length = 16)
    private String branchPhone;

    @Column(name = "check_in_time")
    private LocalTime checkInTime;

    @Column(name = "check_out_time")
    private LocalTime checkOutTime;

    protected BranchInfo() {
        // for JPA
    }

    public BranchInfo(UUID branchId) {
        this.branchId = branchId;
    }

    /** Replaces every field with catalogue's current state. */
    public void copyFrom(UUID providerId, String branchName, String addressLine, String city, String country,
                         String timeZone, String branchPhone, LocalTime checkInTime, LocalTime checkOutTime) {
        this.providerId = providerId;
        this.branchName = branchName;
        this.addressLine = addressLine;
        this.city = city;
        this.country = country;
        this.timeZone = timeZone;
        this.branchPhone = branchPhone;
        this.checkInTime = checkInTime;
        this.checkOutTime = checkOutTime;
    }

    public UUID getBranchId() {
        return branchId;
    }

    public UUID getProviderId() {
        return providerId;
    }

    public String getBranchName() {
        return branchName;
    }

    public String getAddressLine() {
        return addressLine;
    }

    public String getCity() {
        return city;
    }

    public String getCountry() {
        return country;
    }

    public String getTimeZone() {
        return timeZone;
    }

    /** The branch's public desk phone (the receptionist contact in a booking reply). */
    public String getBranchPhone() {
        return branchPhone;
    }

    public LocalTime getCheckInTime() {
        return checkInTime;
    }

    public LocalTime getCheckOutTime() {
        return checkOutTime;
    }
}
