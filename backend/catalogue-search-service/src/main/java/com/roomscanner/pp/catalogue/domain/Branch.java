package com.roomscanner.pp.catalogue.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A provider's branch: one property at one address (data model {@code Branch}, PP-ROOM-S01). Stored in the shard
 * of its country, {@code shard_vn} or {@code shard_sg}. Table created by {@code db/migration/shard/V2__branches.sql}.
 */
@Entity
@Table(name = "branch")
public class Branch {

    @Id
    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "provider_id", nullable = false)
    private UUID providerId;

    @Column(name = "branch_name", nullable = false, length = 150)
    private String branchName;

    @Column(name = "description", length = 2000)
    private String description;

    @Column(name = "address_line", nullable = false, length = 255)
    private String addressLine;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    /** Shard key: ISO country code, {@code VN} or {@code SG}. Stored as {@code char(2)}. */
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

    @Column(name = "archived", nullable = false)
    private boolean archived;

    protected Branch() {
        // for JPA
    }

    public Branch(UUID branchId, UUID providerId, String country) {
        this.branchId = branchId;
        this.providerId = providerId;
        this.country = country;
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

    public void setBranchName(String branchName) {
        this.branchName = branchName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getAddressLine() {
        return addressLine;
    }

    public void setAddressLine(String addressLine) {
        this.addressLine = addressLine;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getCountry() {
        return country;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public void setTimeZone(String timeZone) {
        this.timeZone = timeZone;
    }

    public String getBranchPhone() {
        return branchPhone;
    }

    public void setBranchPhone(String branchPhone) {
        this.branchPhone = branchPhone;
    }

    public LocalTime getCheckInTime() {
        return checkInTime;
    }

    public void setCheckInTime(LocalTime checkInTime) {
        this.checkInTime = checkInTime;
    }

    public LocalTime getCheckOutTime() {
        return checkOutTime;
    }

    public void setCheckOutTime(LocalTime checkOutTime) {
        this.checkOutTime = checkOutTime;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }
}
