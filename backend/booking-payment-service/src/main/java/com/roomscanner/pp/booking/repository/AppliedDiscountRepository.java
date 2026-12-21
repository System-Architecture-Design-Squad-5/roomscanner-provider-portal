package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.AppliedDiscount;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for {@code AppliedDiscount} (keyed by quote ID), in the shard set in {@code ShardContext}. */
public interface AppliedDiscountRepository extends JpaRepository<AppliedDiscount, UUID> {
}
