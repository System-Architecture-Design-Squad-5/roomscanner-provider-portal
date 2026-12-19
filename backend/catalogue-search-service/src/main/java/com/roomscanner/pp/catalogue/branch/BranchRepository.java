package com.roomscanner.pp.catalogue.branch;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Reads and writes the {@code branch} table of the shard set in {@code ShardContext}. Call it inside
 * {@code ShardContext.call("shard_vn", ...)}: without a shard, queries go to the global schema, which has no
 * branch table.
 */
public interface BranchRepository extends JpaRepository<Branch, UUID> {

    /** The provider's branches in the current shard, by name. */
    List<Branch> findByProviderIdOrderByBranchNameAsc(UUID providerId);
}
