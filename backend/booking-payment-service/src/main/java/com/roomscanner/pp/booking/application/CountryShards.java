package com.roomscanner.pp.booking.application;

import java.util.List;
import java.util.Map;

/** booking's shards: one schema per branch country (data model T30). */
public final class CountryShards {

    /** Every shard, in a fixed order. */
    public static final List<String> SHARDS = List.of("shard_vn", "shard_sg");

    private static final Map<String, String> BY_COUNTRY = Map.of("VN", "shard_vn", "SG", "shard_sg");
    private static final Map<String, String> BY_SHARD = Map.of("shard_vn", "VN", "shard_sg", "SG");

    private CountryShards() {
    }

    /** {@code VN} → {@code shard_vn}. */
    public static String shardOf(String country) {
        String shard = country == null ? null : BY_COUNTRY.get(country);
        if (shard == null) {
            throw new IllegalArgumentException("country must be VN or SG, got " + country);
        }
        return shard;
    }

    /** {@code shard_vn} → {@code VN}. */
    public static String countryOf(String shard) {
        String country = shard == null ? null : BY_SHARD.get(shard);
        if (country == null) {
            throw new IllegalArgumentException("unknown shard " + shard);
        }
        return country;
    }

    public static boolean isShard(String name) {
        return BY_SHARD.containsKey(name);
    }
}
