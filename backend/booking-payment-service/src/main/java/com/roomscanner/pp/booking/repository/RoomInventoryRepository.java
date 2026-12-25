package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.RoomInventory;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for {@code RoomInventory}, in the shard set in {@code ShardContext} by the caller. */
public interface RoomInventoryRepository extends JpaRepository<RoomInventory, UUID> {
}
