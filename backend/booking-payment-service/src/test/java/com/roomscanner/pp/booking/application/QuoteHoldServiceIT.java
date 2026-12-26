package com.roomscanner.pp.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.support.MutableClock;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.DiscountType;
import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import com.roomscanner.pp.common.types.PaymentMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Quote holds against a real PostgreSQL (#241): the hold and its exact price are stored together, a resend never
 * extends or recreates a hold, a new quote replaces the customer's previous hold, capacity follows D-05, and an
 * expired hold is released once while a consumed quote is never expired.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class QuoteHoldServiceIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    static final MutableClock CLOCK = new MutableClock(Instant.parse("2027-04-01T03:00:00Z"));
    static final LocalDate APR_10 = LocalDate.parse("2027-04-10");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("BOOKING_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("BOOKING_DB_USER", POSTGRES::getUsername);
        registry.add("BOOKING_DB_PASSWORD", POSTGRES::getPassword);
    }

    @TestConfiguration
    static class TestClock {
        @Bean
        @Primary
        MutableClock testClock() {
            return CLOCK;
        }
    }

    @Autowired
    QuoteHoldService holds;
    @Autowired
    HoldExpiryWatcher watcher;
    @Autowired
    CatalogueReplicaService replicas;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void placesTheHoldWithItsExactPriceForFifteenMinutes() {
        UUID room = room("VN", 5, 2500);
        QuoteHolds.Discount premium = new QuoteHolds.Discount(UUID.randomUUID(), "Premium 15% Off",
                DiscountType.PERCENTAGE, 15, Money.usd(2250));

        QuoteHolds.Held held = holds.placeHold(request("cust-1", room, APR_10, 3, 2, premium));

        // the contract's own example: 2 rooms x 3 nights x 25.00, minus 15%
        assertThat(held.replayed()).isFalse();
        assertThat(held.nights()).isEqualTo(3);
        assertThat(held.subtotal()).isEqualTo(Money.usd(15000));
        assertThat(held.discount().amount()).isEqualTo(Money.usd(2250));
        assertThat(held.total()).isEqualTo(Money.usd(12750));
        assertThat(held.country()).isEqualTo("VN");
        assertThat(held.providerId()).isNotNull();
        assertThat(held.holdExpiresAt()).isEqualTo(held.createdAt().plus(Duration.ofMinutes(15)));

        assertThat(status(held.quoteId())).isEqualTo("ACTIVE");
        assertThat(heldPerNight(room)).containsExactly(2, 2, 2);
        assertThat(holds.availableQuantity(room, APR_10, APR_10.plusDays(3))).isEqualTo(3);
        assertThat(jdbc.queryForObject("select amount_minor from shard_vn.applied_discount where quote_id = ?",
                Long.class, held.quoteId())).isEqualTo(2250);
    }

    @Test
    void aResendReturnsTheOriginalQuoteAndNeverExtendsOrRecreatesTheHold() {
        UUID room = room("VN", 5, 2500);
        QuoteHolds.Place request = request("cust-2", room, APR_10, 2, 1, null);
        QuoteHolds.Held first = holds.placeHold(request);

        CLOCK.advance(Duration.ofMinutes(5));
        QuoteHolds.Held resent = holds.placeHold(request);

        assertThat(resent.replayed()).isTrue();
        assertThat(resent.quoteId()).isEqualTo(first.quoteId());
        assertThat(resent.holdExpiresAt()).isEqualTo(first.holdExpiresAt());
        assertThat(heldPerNight(room)).containsExactly(1, 1);

        // after expiry, a resend still answers with the original (expired) quote and holds nothing
        CLOCK.advance(Duration.ofMinutes(11));
        assertThat(holds.expire("shard_vn", first.quoteId())).isTrue();
        QuoteHolds.Held late = holds.placeHold(request);

        assertThat(late.replayed()).isTrue();
        assertThat(late.holdExpiresAt()).isEqualTo(first.holdExpiresAt());
        assertThat(status(first.quoteId())).isEqualTo("EXPIRED");
        assertThat(heldPerNight(room)).containsExactly(0, 0);
    }

    @Test
    void aResendWithDifferentInputIsAnIdempotencyConflict() {
        UUID room = room("VN", 5, 2500);
        QuoteHolds.Place request = request("cust-3", room, APR_10, 2, 1, null);
        holds.placeHold(request);

        QuoteHolds.Place changed = withQuantity(request, 2);

        assertThatThrownBy(() -> holds.placeHold(changed))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.IDEMPOTENCY_CONFLICT));
        assertThat(heldPerNight(room)).containsExactly(1, 1);
    }

    @Test
    void aNewQuoteReplacesTheCustomersPreviousHoldOnTheRoom() {
        UUID room = room("VN", 5, 2500);
        QuoteHolds.Held first = holds.placeHold(request("cust-4", room, APR_10, 2, 3, null));
        QuoteHolds.Held second = holds.placeHold(request("cust-4", room, APR_10.plusDays(1), 2, 1, null));

        assertThat(status(first.quoteId())).isEqualTo("REPLACED");
        assertThat(status(second.quoteId())).isEqualTo("ACTIVE");
        // Apr 10: first only (released), Apr 11: second only, Apr 12: second only
        assertThat(heldPerNight(room)).containsExactly(0, 1, 1);
    }

    @Test
    void notEnoughRoomsFailsWithTheAvailableQuantityAndKeepsThePreviousHold() {
        UUID room = room("VN", 3, 2500);
        holds.placeHold(request("other", room, APR_10, 1, 2, null));
        QuoteHolds.Held mine = holds.placeHold(request("cust-5", room, APR_10, 1, 1, null));

        // replacing my 1 room with 3: only 1 is free once mine is released, so it fails and mine stays
        assertThatThrownBy(() -> holds.placeHold(request("cust-5", room, APR_10, 1, 3, null)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(BookingErrorCode.INSUFFICIENT_AVAILABILITY);
                    assertThat(e.toApiError("r", Instant.now()).getExtensions()).containsEntry("availableQuantity", 1);
                });
        assertThat(status(mine.quoteId())).isEqualTo("ACTIVE");
        assertThat(heldPerNight(room)).containsExactly(3);
    }

    @Test
    void availabilityIsCapacityLessTheBusiestNight() {
        UUID room = room("SG", 2, 9000);
        holds.placeHold(request("a", room, APR_10, 2, 1, null));               // Apr 10-11
        holds.placeHold(request("b", room, APR_10.plusDays(1), 2, 1, null));   // Apr 11-12

        assertThat(holds.availableQuantity(room, APR_10, APR_10.plusDays(1))).isEqualTo(1);
        assertThat(holds.availableQuantity(room, APR_10, APR_10.plusDays(3))).isZero();  // Apr 11 is full
        assertThat(jdbc.queryForObject("select count(*) from shard_sg.quote where room_id = ?", Integer.class,
                room)).isEqualTo(2);
    }

    @Test
    void anExpiredHoldIsReleasedOnceAndOnlyAfterItsFifteenMinutes() {
        UUID room = room("VN", 5, 2500);
        QuoteHolds.Held held = holds.placeHold(request("cust-6", room, APR_10, 2, 2, null));

        assertThat(holds.expire("shard_vn", held.quoteId())).isFalse();      // not yet
        CLOCK.advance(Duration.ofMinutes(15));
        assertThat(holds.expire("shard_vn", held.quoteId())).isTrue();
        assertThat(holds.expire("shard_vn", held.quoteId())).isFalse();      // Redis and sweeper both fire

        assertThat(status(held.quoteId())).isEqualTo("EXPIRED");
        assertThat(heldPerNight(room)).containsExactly(0, 0);
    }

    @Test
    void theSweeperReleasesOverdueHoldsButNeverAConsumedQuote() {
        UUID room = room("VN", 5, 2500);
        QuoteHolds.Held abandoned = holds.placeHold(request("cust-7", room, APR_10, 2, 1, null));
        QuoteHolds.Held booked = holds.placeHold(request("cust-8", room, APR_10, 2, 2, null));
        consumeAsBooking(booked);                                            // what #202 will do

        CLOCK.advance(Duration.ofMinutes(16));
        watcher.sweep();

        assertThat(status(abandoned.quoteId())).isEqualTo("EXPIRED");
        assertThat(status(booked.quoteId())).isEqualTo("CONSUMED");
        assertThat(heldPerNight(room)).containsExactly(0, 0);
        assertThat(jdbc.queryForList("""
                select reserved_quantity from shard_vn.room_night_inventory where room_id = ? order by stay_date""",
                Integer.class, room)).containsExactly(2, 2);
        assertThat(holds.availableQuantity(room, APR_10, APR_10.plusDays(2))).isEqualTo(3);
    }

    @Test
    void anOverdueHoldDoesNotBlockANewQuoteEvenBeforeTheSweeperRuns() {
        UUID room = room("VN", 1, 2500);
        QuoteHolds.Held abandoned = holds.placeHold(request("cust-9", room, APR_10, 1, 1, null));
        CLOCK.advance(Duration.ofMinutes(15));

        QuoteHolds.Held next = holds.placeHold(request("cust-10", room, APR_10, 1, 1, null));

        assertThat(status(abandoned.quoteId())).isEqualTo("EXPIRED");
        assertThat(status(next.quoteId())).isEqualTo("ACTIVE");
        assertThat(heldPerNight(room)).containsExactly(1);
    }

    @Test
    void twoCustomersRacingForTheLastRoomCannotBothHoldIt() throws Exception {
        UUID room = room("VN", 2, 2500);
        // someone already holds 1 of the 2 rooms, so the night rows exist (no insert to queue behind)
        holds.placeHold(request("earlier", room, APR_10, 2, 1, null));
        int racers = 6;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(racers);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < racers; i++) {
            QuoteHolds.Place request = request("racer-" + i, room, APR_10, 2, 1, null);
            Callable<Boolean> attempt = () -> {
                start.await();
                try {
                    holds.placeHold(request);
                    return true;
                } catch (ApiException e) {
                    assertThat(e.errorCode()).isEqualTo(BookingErrorCode.INSUFFICIENT_AVAILABILITY);
                    return false;
                }
            };
            results.add(pool.submit(attempt));
        }
        start.countDown();
        int winners = 0;
        for (Future<Boolean> result : results) {
            if (result.get(30, TimeUnit.SECONDS)) {
                winners++;
            }
        }
        pool.shutdown();

        assertThat(winners).isEqualTo(1);
        assertThat(heldPerNight(room)).containsExactly(2, 2);
    }

    @Test
    void unknownOrArchivedRoomsAndBadInputAreRejected() {
        UUID archived = room("VN", 2, 2500);
        archive(archived);

        assertThatThrownBy(() -> holds.placeHold(request("c", UUID.randomUUID(), APR_10, 1, 1, null)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.RESOURCE_NOT_FOUND));
        assertThatThrownBy(() -> holds.placeHold(request("c", archived, APR_10, 1, 1, null)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.RESOURCE_NOT_FOUND));
        assertThatThrownBy(() -> holds.placeHold(request("c", archived, APR_10, 0, 1, null)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR));
        assertThatThrownBy(() -> holds.placeHold(request("c", archived, APR_10, 31, 1, null)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR));
    }

    @Test
    void aDirectPayPalQuoteIsRefusedAndHoldsNothing() {
        UUID room = room("VN", 2, 2500);
        QuoteHolds.Place escrow = request("cust-direct", room, APR_10, 1, 1, null);
        QuoteHolds.Place direct = new QuoteHolds.Place(escrow.quoteId(), escrow.sourcePlatform(),
                escrow.customerId(), escrow.roomId(), escrow.checkInDate(), escrow.checkOutDate(), escrow.quantity(),
                escrow.adults(), escrow.children(), PaymentMode.DIRECT, escrow.membership(),
                escrow.unitPricePerNight(), escrow.discount(), escrow.payeeAccountId());

        assertThatThrownBy(() -> holds.placeHold(direct)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.BUSINESS_RULE_VIOLATION));
        assertThat(heldPerNight(room)).allMatch(held -> held == 0);
        assertThat(jdbc.queryForObject("select count(*) from shard_vn.quote where quote_id = ?", Integer.class,
                direct.quoteId())).isZero();
    }

    @Test
    void theSameRequestAlwaysGetsTheSameQuoteId() {
        UUID key = UUID.randomUUID();
        assertThat(QuoteHoldService.quoteIdFor("CP", key)).isEqualTo(QuoteHoldService.quoteIdFor("CP", key));
        assertThat(QuoteHoldService.quoteIdFor("CP", key)).isNotEqualTo(QuoteHoldService.quoteIdFor("PMS", key));
    }

    // ---------------------------------------------------------------------------------------------------------

    private UUID room(String country, int totalQuantity, long priceMinor) {
        boolean sg = country.equals("SG");
        CatalogueEvents.Branch branch = new CatalogueEvents.Branch(UUID.randomUUID(), UUID.randomUUID(),
                "Branch", "1 Main Street", sg ? "Singapore" : "Hoi An", country,
                sg ? "Asia/Singapore" : "Asia/Ho_Chi_Minh", null, LocalTime.of(14, 0), LocalTime.of(12, 0));
        CatalogueEvents.Room room = new CatalogueEvents.Room(UUID.randomUUID(), branch.branchId(), country,
                "Deluxe Double", 2, totalQuantity, Money.usd(priceMinor));
        replicas.applyBranch(branch);
        replicas.applyRoom(room, false);
        return room.roomId();
    }

    private void archive(UUID roomId) {
        jdbc.update("update shard_vn.room_inventory set archived = true where room_id = ?", roomId);
    }

    private static QuoteHolds.Place request(String customerId, UUID roomId, LocalDate checkIn, int nights,
                                            int quantity, QuoteHolds.Discount discount) {
        return new QuoteHolds.Place(QuoteHoldService.quoteIdFor("CP", UUID.randomUUID()), "CP", customerId, roomId,
                checkIn, checkIn.plusDays(nights), quantity, quantity + 1, 0, PaymentMode.ESCROW,
                new QuoteHolds.Membership(discount == null ? MembershipTier.STANDARD : MembershipTier.PREMIUM,
                        discount == null ? MembershipStatus.NONE : MembershipStatus.ACTIVE, null),
                Money.usd(2500), discount, "acct_test");
    }

    private static QuoteHolds.Place withQuantity(QuoteHolds.Place r, int quantity) {
        return new QuoteHolds.Place(r.quoteId(), r.sourcePlatform(), r.customerId(), r.roomId(), r.checkInDate(),
                r.checkOutDate(), quantity, r.adults(), r.children(), r.paymentMode(), r.membership(),
                r.unitPricePerNight(), r.discount(), r.payeeAccountId());
    }

    private String status(UUID quoteId) {
        return jdbc.queryForObject("""
                select status from shard_vn.quote where quote_id = ?
                union all select status from shard_sg.quote where quote_id = ?""", String.class, quoteId, quoteId);
    }

    /** Held rooms on each night of the room's stays, in date order. */
    private List<Integer> heldPerNight(UUID roomId) {
        return jdbc.queryForList("""
                select held_quantity from (
                  select stay_date, held_quantity from shard_vn.room_night_inventory where room_id = ?
                  union all select stay_date, held_quantity from shard_sg.room_night_inventory where room_id = ?
                ) nights order by stay_date""", Integer.class, roomId, roomId);
    }

    /** Stand-in for #202: the quote becomes a booking and its rooms move from held to reserved. */
    private void consumeAsBooking(QuoteHolds.Held held) {
        jdbc.update("update shard_vn.quote set status = 'CONSUMED' where quote_id = ?", held.quoteId());
        jdbc.update("""
                update shard_vn.room_night_inventory
                set held_quantity = held_quantity - ?, reserved_quantity = reserved_quantity + ?
                where room_id = ? and stay_date >= ? and stay_date < ?""", held.quantity(), held.quantity(),
                held.roomId(), held.checkInDate(), held.checkOutDate());
    }
}
