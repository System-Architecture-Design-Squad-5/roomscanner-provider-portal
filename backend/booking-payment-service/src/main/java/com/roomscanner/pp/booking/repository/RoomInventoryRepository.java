package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.RoomInventory;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Data access for {@code RoomInventory}, in the shard set in {@code ShardContext} by the caller. */
public interface RoomInventoryRepository extends JpaRepository<RoomInventory, UUID> {

    /**
     * Reads the room and locks its row until the transaction ends ({@code SELECT ... FOR UPDATE}). Every change to
     * the room's holds and reservations takes this lock first, so they happen one at a time per room and can't
     * deadlock on the night rows.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RoomInventory r where r.roomId = :roomId")
    Optional<RoomInventory> lockById(@Param("roomId") UUID roomId);
}
