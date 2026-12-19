package com.roomscanner.pp.catalogue.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * The countries of the squad's sub-region (PP-ROOM-S01, report §1.4). Each country is one shard (BE-M07) and has
 * one time zone, so the time zone is derived from the country instead of being typed in by the receptionist.
 */
public enum BranchCountry {

    VN("shard_vn", "Asia/Ho_Chi_Minh"),
    SG("shard_sg", "Asia/Singapore");

    private final String shard;
    private final String timeZone;

    BranchCountry(String shard, String timeZone) {
        this.shard = shard;
        this.timeZone = timeZone;
    }

    public String shard() {
        return shard;
    }

    public String timeZone() {
        return timeZone;
    }

    /** {@code "vn"}, {@code "VN"} → VN; anything outside the sub-region → empty. */
    public static Optional<BranchCountry> parse(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String upper = code.trim().toUpperCase();
        return Arrays.stream(values()).filter(c -> c.name().equals(upper)).findFirst();
    }
}
