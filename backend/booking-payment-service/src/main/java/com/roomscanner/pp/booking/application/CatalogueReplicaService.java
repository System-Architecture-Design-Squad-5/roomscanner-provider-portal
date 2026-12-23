package com.roomscanner.pp.booking.application;

import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.booking.domain.BranchInfo;
import com.roomscanner.pp.booking.domain.RoomInventory;
import com.roomscanner.pp.booking.repository.BranchInfoRepository;
import com.roomscanner.pp.booking.repository.RoomInventoryRepository;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Keeps booking's copies of catalogue's branches and rooms up to date from {@code pp.room.events.v1} (BE-U02,
 * BE-U03). Every event carries the full state, so applying it replaces the copy: the same event applied twice gives
 * the same result, which makes Kafka redelivery safe. Each copy is stored in its country's shard.
 *
 * <p>Uses {@link TransactionTemplate}: the shard must be chosen before the transaction takes its connection.
 */
@Service
public class CatalogueReplicaService {

    private static final Map<String, String> SHARDS = Map.of("VN", "shard_vn", "SG", "shard_sg");

    private final BranchInfoRepository branches;
    private final RoomInventoryRepository rooms;
    private final TransactionTemplate tx;

    public CatalogueReplicaService(BranchInfoRepository branches, RoomInventoryRepository rooms,
                                   TransactionTemplate tx) {
        this.branches = branches;
        this.rooms = rooms;
        this.tx = tx;
    }

    /** {@code BRANCH_CREATED} / {@code BRANCH_UPDATED}: insert or replace the branch copy. */
    public void applyBranch(CatalogueEvents.Branch event) {
        ShardContext.run(shard(event.country()), () -> tx.executeWithoutResult(status -> {
            BranchInfo branch = branches.findById(event.branchId()).orElseGet(() -> new BranchInfo(event.branchId()));
            branch.copyFrom(event.providerId(), event.branchName(), event.addressLine(), event.city(),
                    event.country(), event.timeZone(), event.branchPhone(), event.checkInTime(),
                    event.checkOutTime());
            branches.save(branch);
        }));
    }

    /**
     * {@code ROOM_CREATED} / {@code ROOM_UPDATED} ({@code archived = false}) and {@code ROOM_ARCHIVED}
     * ({@code archived = true}): insert or replace the room copy. An archived room stays, so bookings that point
     * to it keep working (PP-ROOM-S04).
     */
    public void applyRoom(CatalogueEvents.Room event, boolean archived) {
        ShardContext.run(shard(event.country()), () -> tx.executeWithoutResult(status -> {
            RoomInventory room = rooms.findById(event.roomId()).orElseGet(() -> new RoomInventory(event.roomId()));
            room.copyFrom(event.branchId(), event.name(), event.pricePerNight().amountMinor(),
                    event.totalQuantity(), event.maxOccupancy(), archived);
            rooms.save(room);
        }));
    }

    private static String shard(String country) {
        String shard = country == null ? null : SHARDS.get(country);
        if (shard == null) {
            throw new IllegalArgumentException("country must be VN or SG, got " + country);
        }
        return shard;
    }
}
