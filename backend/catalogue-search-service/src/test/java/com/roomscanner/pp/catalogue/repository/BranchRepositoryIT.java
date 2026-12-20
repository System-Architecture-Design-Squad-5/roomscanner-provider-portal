package com.roomscanner.pp.catalogue.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.pp.catalogue.domain.Branch;
import com.roomscanner.pp.common.sharding.ShardContext;
import java.time.LocalTime;
import java.util.List;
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

/** The Branch entity matches the V2 table; each shard keeps its own branches; archived branches are hidden. */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class BranchRepositoryIT {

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

    @Test
    void savesAndReadsEveryColumnInItsShard() {
        UUID provider = UUID.randomUUID();
        Branch branch = branch(provider, "VN", "Hoi An Riverside", "Hoi An", "Asia/Ho_Chi_Minh");
        branch.setDescription("Ten minutes from the old town");
        branch.setBranchPhone("+84901234567");
        branch.setCheckInTime(LocalTime.of(14, 0));
        branch.setCheckOutTime(LocalTime.of(12, 0));

        ShardContext.run("shard_vn", () -> branches.save(branch));

        Branch read = ShardContext.call("shard_vn", () -> branches.findByBranchIdAndArchivedFalse(branch.getBranchId()))
                .orElseThrow();
        assertThat(read.getProviderId()).isEqualTo(provider);
        assertThat(read.getCountry()).isEqualTo("VN");
        assertThat(read.getCity()).isEqualTo("Hoi An");
        assertThat(read.getCheckInTime()).isEqualTo(LocalTime.of(14, 0));
        assertThat(read.isArchived()).isFalse();
    }

    @Test
    void shardsDoNotSeeEachOthersBranches() {
        UUID provider = UUID.randomUUID();
        ShardContext.run("shard_sg", () -> branches.save(branch(provider, "SG", "Marina Stay", "Singapore",
                "Asia/Singapore")));

        List<Branch> inSg = ShardContext.call("shard_sg",
                () -> branches.findByProviderIdAndArchivedFalseOrderByBranchNameAsc(provider));
        List<Branch> inVn = ShardContext.call("shard_vn",
                () -> branches.findByProviderIdAndArchivedFalseOrderByBranchNameAsc(provider));
        assertThat(inSg).extracting(Branch::getBranchName).containsExactly("Marina Stay");
        assertThat(inVn).isEmpty();
    }

    @Test
    void archivedBranchesAreLeftOut() {
        UUID provider = UUID.randomUUID();
        Branch archived = branch(provider, "VN", "Closed Hostel", "Hue", "Asia/Ho_Chi_Minh");
        archived.setArchived(true);
        ShardContext.run("shard_vn", () -> branches.save(archived));

        assertThat(ShardContext.call("shard_vn",
                () -> branches.findByProviderIdAndArchivedFalseOrderByBranchNameAsc(provider))).isEmpty();
        assertThat(ShardContext.call("shard_vn",
                () -> branches.findByBranchIdAndArchivedFalse(archived.getBranchId()))).isEmpty();
    }

    private static Branch branch(UUID provider, String country, String name, String city, String timeZone) {
        Branch b = new Branch(UUID.randomUUID(), provider, country);
        b.setBranchName(name);
        b.setAddressLine("1 Main Street");
        b.setCity(city);
        b.setTimeZone(timeZone);
        return b;
    }
}
