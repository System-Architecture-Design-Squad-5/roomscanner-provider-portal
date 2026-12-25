package com.roomscanner.pp.catalogue.repository;

import com.roomscanner.pp.catalogue.domain.RoomIdentity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data-access layer for {@code RoomIdentity}, in the shard set in {@code ShardContext} by the caller. */
public interface RoomIdentityRepository extends JpaRepository<RoomIdentity, UUID> {
}
