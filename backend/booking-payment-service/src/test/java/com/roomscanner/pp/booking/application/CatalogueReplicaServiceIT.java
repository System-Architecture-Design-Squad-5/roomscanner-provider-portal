package com.roomscanner.pp.booking.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.booking.domain.BranchInfo;
import com.roomscanner.pp.booking.domain.RoomInventory;
import com.roomscanner.pp.booking.repository.BranchInfoRepository;
import com.roomscanner.pp.booking.repository.RoomInventoryRepository;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * booking's copies of catalogue's branches and rooms against a real PostgreSQL: the entities match the V2 tables,
 * an event replaces the copy, the same event twice changes nothing, and each country keeps its own copies.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class CatalogueReplicaServiceIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("BOOKING_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("BOOKING_DB_USER", POSTGRES::getUsername);
        registry.add("BOOKING_DB_PASSWORD", POSTGRES::getPassword);
    }

    @Autowired
    CatalogueReplicaService replicas;
    @Autowired
    BranchInfoRepository branches;
    @Autowired
    RoomInventoryRepository rooms;

    @Test
    void eventsCreateThenReplaceTheCopiesAndRedeliveryChangesNothing() {
        CatalogueEvents.Branch branch = branch("VN");
        CatalogueEvents.Room room = room(branch, 5, 4500);

        replicas.applyBranch(branch);
        replicas.applyRoom(room, false);
        replicas.applyRoom(room, false);                              // redelivered: same result
        replicas.applyRoom(room(branch, room.roomId(), 8, 5000), false); // ROOM_UPDATED

        BranchInfo savedBranch = inShard("shard_vn", () -> branches.findById(branch.branchId()).orElseThrow());
        assertThat(savedBranch.getProviderId()).isEqualTo(branch.providerId());
        assertThat(savedBranch.getTimeZone()).isEqualTo("Asia/Ho_Chi_Minh");
        assertThat(savedBranch.getCheckInTime()).isEqualTo(LocalTime.of(14, 0));

        RoomInventory savedRoom = inShard("shard_vn", () -> rooms.findById(room.roomId()).orElseThrow());
        assertThat(savedRoom.getTotalQuantity()).isEqualTo(8);
        assertThat(savedRoom.getPricePerNightMinor()).isEqualTo(5000);
        assertThat(savedRoom.isArchived()).isFalse();
        assertThat(inShard("shard_vn", () -> rooms.count())).isEqualTo(1);

        replicas.applyRoom(room, true);                               // ROOM_ARCHIVED: kept, marked
        assertThat(inShard("shard_vn", () -> rooms.findById(room.roomId()).orElseThrow().isArchived())).isTrue();
    }

    @Test
    void eachCountryKeepsItsOwnCopies() {
        CatalogueEvents.Branch sg = branch("SG");
        replicas.applyBranch(sg);
        replicas.applyRoom(room(sg, 3, 9000), false);

        assertThat(inShard("shard_sg", () -> branches.findById(sg.branchId()))).isPresent();
        assertThat(inShard("shard_vn", () -> branches.findById(sg.branchId()))).isEmpty();
    }

    private static <T> T inShard(String shard, java.util.function.Supplier<T> work) {
        return ShardContext.call(shard, work);
    }

    private static CatalogueEvents.Branch branch(String country) {
        boolean sg = country.equals("SG");
        return new CatalogueEvents.Branch(UUID.randomUUID(), UUID.randomUUID(), "Branch " + country,
                "1 Main Street", sg ? "Singapore" : "Hoi An", country, sg ? "Asia/Singapore" : "Asia/Ho_Chi_Minh",
                null, LocalTime.of(14, 0), LocalTime.of(12, 0));
    }

    private static CatalogueEvents.Room room(CatalogueEvents.Branch branch, int quantity, long priceMinor) {
        return room(branch, UUID.randomUUID(), quantity, priceMinor);
    }

    private static CatalogueEvents.Room room(CatalogueEvents.Branch branch, UUID roomId, int quantity,
                                             long priceMinor) {
        return new CatalogueEvents.Room(roomId, branch.branchId(), branch.country(), "Deluxe Double", 2, quantity,
                Money.usd(priceMinor));
    }
}
