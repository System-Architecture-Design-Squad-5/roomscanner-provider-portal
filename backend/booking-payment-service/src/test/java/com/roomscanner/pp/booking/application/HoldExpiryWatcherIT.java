package com.roomscanner.pp.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.integration.HoldExpiryKeys;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import com.roomscanner.pp.common.types.PaymentMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * HoldExpiryWatcher with a real Redis (expired-key events on, as in infra/) and PostgreSQL, holds of 2 seconds:
 * the Redis expiry event releases a hold by itself, and when that signal is lost the sweeper releases it, once.
 */
@SpringBootTest(properties = {
        "pp.booking.holds.ttl=2s",
        "pp.booking.holds.redis-expiry=true"
})
@ActiveProfiles("test")
@Testcontainers
class HoldExpiryWatcherIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @Container
    @SuppressWarnings("resource")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379)
            .withCommand("redis-server", "--notify-keyspace-events", "Ex");

    @DynamicPropertySource
    static void datastores(DynamicPropertyRegistry registry) {
        registry.add("BOOKING_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("BOOKING_DB_USER", POSTGRES::getUsername);
        registry.add("BOOKING_DB_PASSWORD", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.username", () -> "");     // no ACL users in this container
        registry.add("spring.data.redis.password", () -> "");
    }

    static final LocalDate CHECK_IN = LocalDate.now().plusDays(30);

    @Autowired
    QuoteHoldService holds;
    @Autowired
    HoldExpiryWatcher watcher;
    @Autowired
    CatalogueReplicaService replicas;
    @Autowired
    StringRedisTemplate redis;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void theRedisExpiryEventReleasesTheHoldWithoutTheSweeper() {
        UUID room = room(3);
        QuoteHolds.Held held = holds.placeHold(request(room));

        assertThat(redis.hasKey(HoldExpiryKeys.key("shard_vn", held.quoteId()))).isTrue();
        assertThat(status(held.quoteId())).isEqualTo("ACTIVE");

        // the sweeper runs once an hour in tests, so only the Redis event can release it here
        await().atMost(Duration.ofSeconds(15)).pollInterval(Duration.ofMillis(200))
                .until(() -> status(held.quoteId()).equals("EXPIRED"));
        assertThat(held(room)).isZero();
    }

    @Test
    void whenTheRedisSignalIsLostTheSweeperReleasesTheHoldOnce() throws InterruptedException {
        UUID room = room(3);
        QuoteHolds.Held held = holds.placeHold(request(room));
        redis.delete(HoldExpiryKeys.key("shard_vn", held.quoteId()));      // the signal is lost

        Thread.sleep(Duration.between(Instant.now(), held.holdExpiresAt()).plusMillis(500).toMillis());
        assertThat(status(held.quoteId())).isEqualTo("ACTIVE");               // nobody released it yet

        assertThat(watcher.sweep()).isPositive();
        assertThat(watcher.sweep()).isZero();                               // released once: nothing left to do

        assertThat(status(held.quoteId())).isEqualTo("EXPIRED");
        assertThat(held(room)).isZero();
    }

    private UUID room(int totalQuantity) {
        CatalogueEvents.Branch branch = new CatalogueEvents.Branch(UUID.randomUUID(), UUID.randomUUID(), "Branch",
                "1 Main Street", "Hoi An", "VN", "Asia/Ho_Chi_Minh", null, LocalTime.of(14, 0),
                LocalTime.of(12, 0));
        CatalogueEvents.Room room = new CatalogueEvents.Room(UUID.randomUUID(), branch.branchId(), "VN",
                "Deluxe Double", 2, totalQuantity, Money.usd(2500));
        replicas.applyBranch(branch);
        replicas.applyRoom(room, false);
        return room.roomId();
    }

    private static QuoteHolds.Place request(UUID roomId) {
        return new QuoteHolds.Place(QuoteHoldService.quoteIdFor("CP", UUID.randomUUID()), "CP",
                "cust-" + UUID.randomUUID(), roomId, CHECK_IN, CHECK_IN.plusDays(2), 1, 2, 0, PaymentMode.ESCROW,
                new QuoteHolds.Membership(MembershipTier.STANDARD, MembershipStatus.NONE, null), Money.usd(2500),
                null, null);
    }

    private String status(UUID quoteId) {
        return jdbc.queryForObject("select status from shard_vn.quote where quote_id = ?", String.class, quoteId);
    }

    /** Rooms still held on the busiest night. */
    private int held(UUID roomId) {
        return jdbc.queryForObject("select max(held_quantity) from shard_vn.room_night_inventory where room_id = ?",
                Integer.class, roomId);
    }
}
