package com.roomscanner.pp.catalogue.repository;

import com.roomscanner.pp.catalogue.domain.Room;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Data-access layer for active {@code Room} listings, part of the RoomRepository (ShardRouter) component. Every
 * query runs in the one shard set in {@code ShardContext} by the caller (report §4.2, BE-M07). Archived rooms will
 * live in their own table (#239), so they never appear here.
 */
public interface RoomRepository extends JpaRepository<Room, UUID> {

    /** A branch's rooms by name, with their amenities in the same query. */
    @EntityGraph(attributePaths = "amenities")
    List<Room> findByBranchIdOrderByNameAsc(UUID branchId);
}
