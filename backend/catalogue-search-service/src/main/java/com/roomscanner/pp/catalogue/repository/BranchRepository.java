package com.roomscanner.pp.catalogue.repository;

import com.roomscanner.pp.catalogue.domain.Branch;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Data-access layer for {@code Branch}, part of the RoomRepository (ShardRouter) component. Every query runs in the
 * one shard set in {@code ShardContext} by the caller; it never queries both shards (report §4.2, BE-M07).
 * Archived branches are left out, as the contract requires (01-conventions §5.1).
 */
public interface BranchRepository extends JpaRepository<Branch, UUID> {

    /** The provider's active branches in the current shard, by name. */
    List<Branch> findByProviderIdAndArchivedFalseOrderByBranchNameAsc(UUID providerId);

    /** An active branch of the current shard. */
    Optional<Branch> findByBranchIdAndArchivedFalse(UUID branchId);
}
