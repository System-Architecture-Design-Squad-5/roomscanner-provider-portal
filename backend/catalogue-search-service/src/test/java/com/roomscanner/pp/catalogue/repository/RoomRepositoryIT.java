package com.roomscanner.pp.catalogue.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.pp.catalogue.domain.Amenity;
import com.roomscanner.pp.catalogue.domain.Branch;
import com.roomscanner.pp.catalogue.domain.Room;
import com.roomscanner.pp.catalogue.domain.RoomIdentity;
import com.roomscanner.pp.catalogue.domain.RoomType;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The Room entities match the V3 tables; amenities are saved and replaced; each shard keeps its own rooms. */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class RoomRepositoryIT {

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("CATALOGUE_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("CATALOGUE_DB_USER", POSTGRES::getUsername);
        registry.add("CATALOGUE_DB_PASSWORD", POSTGRES::getPassword);
    }

    @Autowired
    BranchRepository branches;
    @Autowired
    RoomRepository rooms;
    @Autowired
    RoomIdentityRepository identities;
    @Autowired
    TransactionTemplate tx;

    @Test
    void savesAndReadsEveryColumnAndReplacesAmenities() {
        Branch branch = saveBranch("shard_vn", "VN");
        Room room = room(branch, "Deluxe Double", List.of(Amenity.FREE_WIFI, Amenity.PETS_ALLOWED));
        save("shard_vn", room);

        Room read = inShard("shard_vn", () -> {
            Room r = rooms.findById(room.getRoomId()).orElseThrow();
            r.getAmenities();
            return r;
        });
        assertThat(read.getBranchId()).isEqualTo(branch.getBranchId());
        assertThat(read.getCountry()).isEqualTo("VN");
        assertThat(read.getRoomType()).isEqualTo(RoomType.DOUBLE_BED);
        assertThat(read.getPricePerNightMinor()).isEqualTo(4500);
        assertThat(read.getSizeSqm()).isEqualByComparingTo("24.5");
        assertThat(read.getAmenities()).containsExactly(Amenity.FREE_WIFI, Amenity.PETS_ALLOWED);

        inShard("shard_vn", () -> {
            Room r = rooms.findById(room.getRoomId()).orElseThrow();
            r.setAmenities(List.of(Amenity.KITCHEN));
            return rooms.save(r);
        });
        assertThat(inShard("shard_vn", () -> rooms.findById(room.getRoomId()).orElseThrow().getAmenities()))
                .containsExactly(Amenity.KITCHEN);
        assertThat(inShard("shard_vn", () -> identities.findById(room.getRoomId()).orElseThrow().getCountry()))
                .isEqualTo("VN");
    }

    @Test
    void listsABranchsRoomsByNameAndShardsAreSeparate() {
        Branch branch = saveBranch("shard_sg", "SG");
        save("shard_sg", room(branch, "Twin Room", List.of()));
        save("shard_sg", room(branch, "Bunk Dorm", List.of(Amenity.KITCHEN)));

        List<String> inSg = inShard("shard_sg", () -> rooms.findByBranchIdOrderByNameAsc(branch.getBranchId())
                .stream().map(Room::getName).toList());
        assertThat(inSg).containsExactly("Bunk Dorm", "Twin Room");
        assertThat(inShard("shard_vn", () -> rooms.findByBranchIdOrderByNameAsc(branch.getBranchId()))).isEmpty();
    }

    private <T> T inShard(String shard, java.util.function.Supplier<T> work) {
        return ShardContext.call(shard, () -> tx.execute(status -> work.get()));
    }

    private void save(String shard, Room room) {
        inShard(shard, () -> {
            identities.save(new RoomIdentity(room.getRoomId(), room.getCountry()));
            return rooms.save(room);
        });
    }

    private Branch saveBranch(String shard, String country) {
        Branch b = new Branch(UUID.randomUUID(), UUID.randomUUID(), country);
        b.setBranchName("Branch");
        b.setAddressLine("1 Main Street");
        b.setCity(country.equals("SG") ? "Singapore" : "Hoi An");
        b.setTimeZone(country.equals("SG") ? "Asia/Singapore" : "Asia/Ho_Chi_Minh");
        return ShardContext.call(shard, () -> branches.save(b));
    }

    private static Room room(Branch branch, String name, List<Amenity> amenities) {
        Room r = new Room(UUID.randomUUID(), branch.getBranchId(), branch.getCountry());
        r.setName(name);
        r.setRoomType(RoomType.DOUBLE_BED);
        r.setMaxOccupancy(2);
        r.setTotalQuantity(5);
        r.setPricePerNightMinor(4500);
        r.setDescription("River view");
        r.setSizeSqm(new BigDecimal("24.5"));
        r.setBedCount(1);
        r.setAmenities(amenities);
        return r;
    }
}
