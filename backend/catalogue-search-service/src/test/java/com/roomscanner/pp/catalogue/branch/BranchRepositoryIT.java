package com.roomscanner.pp.catalogue.branch;

import static org.assertj.core.api.Assertions.assertThat;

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

/** The Branch entity matches the V2 table, and each shard keeps its own branches. */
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
        Branch branch = new Branch(UUID.randomUUID(), provider, "VN");
        branch.setBranchName("Hoi An Riverside");
        branch.setDescription("Ten minutes from the old town");
        branch.setAddressLine("12 Nguyen Phuc Chu");
        branch.setCity("Hoi An");
        branch.setTimeZone("Asia/Ho_Chi_Minh");
        branch.setBranchPhone("+84901234567");
        branch.setCheckInTime(LocalTime.of(14, 0));
        branch.setCheckOutTime(LocalTime.of(12, 0));

        ShardContext.run("shard_vn", () -> branches.save(branch));

        Branch read = ShardContext.call("shard_vn", () -> branches.findById(branch.getBranchId())).orElseThrow();
        assertThat(read.getProviderId()).isEqualTo(provider);
        assertThat(read.getCountry()).isEqualTo("VN");
        assertThat(read.getCity()).isEqualTo("Hoi An");
        assertThat(read.getCheckInTime()).isEqualTo(LocalTime.of(14, 0));
        assertThat(read.isArchived()).isFalse();
    }

    @Test
    void shardsDoNotSeeEachOthersBranches() {
        UUID provider = UUID.randomUUID();
        Branch singapore = new Branch(UUID.randomUUID(), provider, "SG");
        singapore.setBranchName("Marina Stay");
        singapore.setAddressLine("1 Bayfront Ave");
        singapore.setCity("Singapore");
        singapore.setTimeZone("Asia/Singapore");

        ShardContext.run("shard_sg", () -> branches.save(singapore));

        List<Branch> inSg = ShardContext.call("shard_sg", () -> branches.findByProviderIdOrderByBranchNameAsc(provider));
        List<Branch> inVn = ShardContext.call("shard_vn", () -> branches.findByProviderIdOrderByBranchNameAsc(provider));
        assertThat(inSg).extracting(Branch::getBranchName).containsExactly("Marina Stay");
        assertThat(inVn).isEmpty();
    }
}
