package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.BranchInfo;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for {@code BranchInfo}, in the shard set in {@code ShardContext} by the caller. */
public interface BranchInfoRepository extends JpaRepository<BranchInfo, UUID> {
}
