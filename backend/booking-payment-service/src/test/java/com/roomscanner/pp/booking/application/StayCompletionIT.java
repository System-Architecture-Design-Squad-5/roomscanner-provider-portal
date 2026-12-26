package com.roomscanner.pp.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.booking.application.dto.BookingCommands;
import com.roomscanner.pp.booking.application.dto.BookingWorkflow;
import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.integration.EscrowTransfers;
import com.roomscanner.pp.booking.integration.OutboxSender;
import com.roomscanner.pp.booking.support.MutableClock;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import com.roomscanner.pp.common.types.PaymentGateway;
import com.roomscanner.pp.common.types.PaymentMode;
import com.roomscanner.pp.common.types.PaymentState;
import java.io.File;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Completing stays after checkout (#289) against a real PostgreSQL: a confirmed stay becomes {@code COMPLETED} from
 * 02:00 in its branch's time zone on the day after checkout, with a status history row and one
 * {@code BOOKING_COMPLETED} event in the same transaction, once, whichever instance runs the job and however often.
 * Nothing else changes: not pending or cancelled bookings, not stays still running, not the payment.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class StayCompletionIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    static final Instant BOOKED_AT = Instant.parse("2027-04-01T03:00:00Z");
    static final MutableClock CLOCK = new MutableClock(BOOKED_AT);
    static final LocalDate CHECK_IN = LocalDate.parse("2027-04-10");
    static final LocalDate CHECK_OUT = LocalDate.parse("2027-04-12");
    /** 02:00 on 13 April in Vietnam (UTC+7) and Singapore (UTC+8). */
    static final Instant DUE_VN = Instant.parse("2027-04-12T19:00:00Z");
    static final Instant DUE_SG = Instant.parse("2027-04-12T18:00:00Z");
    static final String CP = "rs.booking.events.v1";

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

    @MockitoBean
    OutboxSender sender;
    @MockitoBean
    EscrowTransfers transfers;
    @MockitoSpyBean
    BookingOutbox outbox;

    @Autowired
    StayCompletionService completion;
    @Autowired
    ApprovalService approvals;
    @Autowired
    CancellationService cancellations;
    @Autowired
    BookingService bookings;
    @Autowired
    BookingWorkflowService workflow;
    @Autowired
    QuoteHoldService holds;
    @Autowired
    CatalogueReplicaService replicas;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ObjectMapper mapper;

    @BeforeEach
    void pendingReleases() {
        when(transfers.release(any())).thenReturn(EscrowTransfers.Result.pending());
    }

    @Test
    void aConfirmedStayCompletesAt0200BranchTimeOnTheDayAfterCheckout() throws Exception {
        Room room = room("VN");
        Booking stay = confirmed(room, "cust-1", CHECK_OUT);

        CLOCK.set(DUE_VN.minusSeconds(1));                                      // 01:59:59 on 13 April
        completion.completeStays();
        assertThat(status(stay)).isEqualTo("CONFIRMED");

        CLOCK.set(DUE_VN);
        completion.completeStays();

        assertThat(status(stay)).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForList("select actor from shard_vn.booking_status_history where booking_id = ? "
                + "and to_status = 'COMPLETED'", String.class, stay.id())).containsExactly("SYSTEM");
        assertThat(events(stay)).containsExactly("1 BOOKING_CREATED", "2 BOOKING_CONFIRMED", "3 BOOKING_COMPLETED");
        JsonNode payload = cpEvent(stay, "BOOKING_COMPLETED").path("payload");
        assertThat(payload.path("booking").path("status").asText()).isEqualTo("COMPLETED");
        assertThat(payload.path("booking").path("updatedAt").asText()).isEqualTo("2027-04-12T19:00:00Z");
        assertThat(payload.has("emailData")).isFalse();                         // CP emails only confirm and cancel
        // No money moves: the release was attempted once, by the approval, and the payment is as it was.
        verify(transfers, times(1)).release(any());
        assertThat(payload.path("booking").path("payment").path("escrowStatus").asText())
                .isEqualTo("RELEASE_PENDING");
        assertThat(jdbc.queryForObject("select p.escrow_status from shard_vn.payment p join shard_vn.booking b "
                + "on b.quote_id = p.quote_id where b.booking_id = ?", String.class, stay.id()))
                .isEqualTo("RELEASE_PENDING");
    }

    @Test
    void eachBranchCompletesAtItsOwnLocalTime() {
        Booking vn = confirmed(room("VN"), "cust-2", CHECK_OUT);
        Booking sg = confirmed(room("SG"), "cust-3", CHECK_OUT);

        CLOCK.set(DUE_SG);                                                      // 02:00 in Singapore, 01:00 in Vietnam
        completion.completeStays();
        assertThat(status(sg)).isEqualTo("COMPLETED");
        assertThat(status(vn)).isEqualTo("CONFIRMED");

        CLOCK.set(DUE_VN);
        completion.completeStays();
        assertThat(status(vn)).isEqualTo("COMPLETED");
    }

    @Test
    void onlyConfirmedStaysWhoseCheckoutHasPassedChange() {
        Room room = room("VN");
        Booking pending = book(room, "cust-4", CHECK_OUT);
        Booking cancelled = book(room, "cust-5", CHECK_OUT);
        cancellations.cancelByReceptionist(room.providerId(), cancelled.id(), "Maintenance");
        Booking stillStaying = confirmed(room, "cust-6", CHECK_OUT.plusDays(1));     // leaves on 13 April

        CLOCK.set(DUE_VN.plus(Duration.ofHours(3)));
        completion.completeStays();

        assertThat(status(pending)).isEqualTo("PENDING_APPROVAL");
        assertThat(status(cancelled)).isEqualTo("CANCELLED");
        assertThat(status(stillStaying)).isEqualTo("CONFIRMED");
        assertThat(events(pending)).containsExactly("1 BOOKING_CREATED");
        assertThat(events(cancelled)).containsExactly("1 BOOKING_CREATED", "2 BOOKING_CANCELLED");
        assertThat(events(stillStaying)).containsExactly("1 BOOKING_CREATED", "2 BOOKING_CONFIRMED");

        CLOCK.set(DUE_VN.plus(Duration.ofDays(1)));                             // 02:00 on 14 April
        completion.completeStays();
        assertThat(status(stillStaying)).isEqualTo("COMPLETED");
    }

    @Test
    void bothInstancesRunningTheJobCompleteAStayOnce() throws Exception {
        Booking stay = confirmed(room("VN"), "cust-7", CHECK_OUT);
        CLOCK.set(DUE_VN);

        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Integer> one = CompletableFuture.supplyAsync(() -> runAfter(start));
        CompletableFuture<Integer> two = CompletableFuture.supplyAsync(() -> runAfter(start));
        start.countDown();
        one.get();
        two.get();
        completion.completeStays();                                             // and again later

        assertThat(status(stay)).isEqualTo("COMPLETED");
        assertThat(events(stay)).containsExactly("1 BOOKING_CREATED", "2 BOOKING_CONFIRMED", "3 BOOKING_COMPLETED");
        assertThat(jdbc.queryForObject("select count(*) from shard_vn.booking_status_history where booking_id = ? "
                + "and to_status = 'COMPLETED'", Integer.class, stay.id())).isEqualTo(1);
    }

    @Test
    void aRunThatStopsHalfwayChangesNothingAndTheNextRunCompletesTheStay() {
        Booking stay = confirmed(room("VN"), "cust-8", CHECK_OUT);
        doThrow(new InstanceDied()).doCallRealMethod().when(outbox)
                .statusEvent(eq(stay.id()), eq("BOOKING_COMPLETED"), isNull());
        CLOCK.set(DUE_VN);

        assertThatThrownBy(() -> completion.completeStays()).isInstanceOf(InstanceDied.class);
        assertThat(status(stay)).isEqualTo("CONFIRMED");                        // rolled back with the event
        assertThat(jdbc.queryForObject("select count(*) from shard_vn.booking_status_history where booking_id = ? "
                + "and to_status = 'COMPLETED'", Integer.class, stay.id())).isZero();

        CLOCK.set(DUE_VN.plus(Duration.ofHours(5)));                            // after a restart, a missed 02:00
        completion.completeStays();
        assertThat(status(stay)).isEqualTo("COMPLETED");
        assertThat(events(stay)).containsExactly("1 BOOKING_CREATED", "2 BOOKING_CONFIRMED", "3 BOOKING_COMPLETED");
    }

    @Test
    void aStayWhoseConfirmationIsNotQueuedYetWaitsForIt() {
        Room room = room("VN");
        Booking stay = book(room, "cust-9", CHECK_OUT);
        // approved after checkout, and the instance stopped before queuing BOOKING_CONFIRMED
        CLOCK.set(DUE_VN.plus(Duration.ofMinutes(10)));
        when(transfers.release(any())).thenThrow(new InstanceDied());
        assertThatThrownBy(() -> approvals.approve(room.providerId(), stay.id())).isInstanceOf(InstanceDied.class);
        doReturn(EscrowTransfers.Result.pending()).when(transfers).release(any());   // when() would call it

        CLOCK.set(DUE_VN.plus(Duration.ofMinutes(15)));
        completion.completeStays();
        assertThat(status(stay)).isEqualTo("CONFIRMED");                        // CP hasn't been told it's confirmed

        approvals.recoverApprovals();
        CLOCK.set(DUE_VN.plus(Duration.ofMinutes(30)));
        completion.completeStays();
        assertThat(events(stay)).containsExactly("1 BOOKING_CREATED", "2 BOOKING_CONFIRMED", "3 BOOKING_COMPLETED");
    }

    @Test
    void aStayConfirmedBeforeTheOutboxExistedStillCompletes() {
        Booking old = book(room("VN"), "cust-10", CHECK_OUT);
        // confirmed before V6: there is no BOOKING_CONFIRMED row, and approval recovery won't add one
        jdbc.update("update shard_vn.booking set status = 'CONFIRMED', updated_at = ? where booking_id = ?",
                java.sql.Timestamp.from(BOOKED_AT), old.id());
        CLOCK.set(DUE_VN);

        completion.completeStays();

        assertThat(status(old)).isEqualTo("COMPLETED");
        assertThat(events(old)).containsExactly("1 BOOKING_CREATED", "2 BOOKING_COMPLETED");
    }

    @Test
    void theReceptionistSeesTheCompletedStayAndItIsFinal() {
        Room room = room("VN");
        Booking stay = confirmed(room, "cust-11", CHECK_OUT);
        CLOCK.set(DUE_VN);
        completion.completeStays();

        assertThat(workflow.list(room.providerId(), BookingWorkflow.Tab.COMPLETED, null, null, null).items())
                .extracting(BookingWorkflow.Row::bookingId, BookingWorkflow.Row::status)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(stay.id(), BookingStatus.COMPLETED));
        assertThat(workflow.list(room.providerId(), BookingWorkflow.Tab.CONFIRMED, null, null, null).items())
                .isEmpty();
        assertThat(workflow.detail(room.providerId(), stay.id()).status()).isEqualTo(BookingStatus.COMPLETED);
        assertThatThrownBy(() -> cancellations.cancelByReceptionist(room.providerId(), stay.id(), null))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.STATE_CONFLICT));
        assertThatThrownBy(() -> approvals.approve(room.providerId(), stay.id()))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.STATE_CONFLICT));
    }

    @Test
    void theCompletionEventCarriesEveryFieldOfTheContractExample() throws Exception {
        Booking stay = confirmed(room("VN"), "cust-12", CHECK_OUT);
        CLOCK.set(DUE_VN);
        completion.completeStays();

        JsonNode examples = mapper.readTree(new File("../common/src/test/resources/contract/asyncapi-examples.json"));
        JsonNode ours = cpEvent(stay, "BOOKING_COMPLETED");
        assertHasKeysOf(example(examples, "BOOKING_COMPLETED"), ours);
        assertThat(ours.path("correlationId").asText()).isEqualTo(stay.id().toString());
        assertThat(jdbc.queryForObject("select message_key from shard_vn.outbox_event where booking_id = ? "
                + "and event_type = 'BOOKING_COMPLETED'", String.class, stay.id())).isEqualTo(stay.id().toString());
    }

    // ---------------------------------------------------------------------------------------------------------

    record Room(UUID roomId, UUID providerId, String country) {

        String shard() {
            return CountryShards.shardOf(country);
        }
    }

    record Booking(UUID id, String shard) {
    }

    /** Stands for the instance stopping: an Error, which the job doesn't catch. */
    static class InstanceDied extends Error {
    }

    private int runAfter(CountDownLatch start) {
        try {
            start.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return completion.completeStays();
    }

    /** A room with 5 units at 25 USD a night, at a branch in Vietnam or Singapore owned by a new provider. */
    private Room room(String country) {
        String zone = country.equals("VN") ? "Asia/Ho_Chi_Minh" : "Asia/Singapore";
        CatalogueEvents.Branch branch = new CatalogueEvents.Branch(UUID.randomUUID(), UUID.randomUUID(),
                "Riverside Homestay", "1 Main Street", country.equals("VN") ? "Hoi An" : "Singapore", country, zone,
                "+842353861234", LocalTime.of(14, 0), LocalTime.of(12, 0));
        CatalogueEvents.Room room = new CatalogueEvents.Room(UUID.randomUUID(), branch.branchId(), country,
                "Deluxe Double", 2, 5, Money.usd(2500));
        replicas.applyBranch(branch);
        replicas.applyRoom(room, false);
        return new Room(room.roomId(), branch.providerId(), country);
    }

    /** A {@code PENDING_APPROVAL} escrow booking of one room from 10 April to {@code checkOut}, made on 1 April. */
    private Booking book(Room room, String customerId, LocalDate checkOut) {
        CLOCK.set(BOOKED_AT);
        QuoteHolds.Membership standard = new QuoteHolds.Membership(MembershipTier.STANDARD, MembershipStatus.NONE,
                null);
        QuoteHolds.Held quote = holds.placeHold(new QuoteHolds.Place(QuoteHoldService.quoteIdFor("CP",
                UUID.randomUUID()), "CP", customerId, room.roomId(), CHECK_IN, checkOut, 1, 2, 0,
                PaymentMode.ESCROW, standard, Money.usd(2500), null, "acct_test"));
        String ref = quote.quoteId().toString();
        BookingCommands.Payment payment = new BookingCommands.Payment(PaymentMode.ESCROW,
                PaymentGateway.STRIPE_SANDBOX, "order-" + ref, "pi_" + ref, "ch_" + ref, PaymentState.CAPTURED_HELD,
                quote.total(), BOOKED_AT);
        BookingCommands.Created created = bookings.createBooking(new BookingCommands.Create("CP", quote.quoteId(),
                new BookingCommands.Customer(customerId, "tim@example.com", "+84901234567", room.country()),
                standard, room.roomId(), CHECK_IN, checkOut, 1, 2, 0, payment, null));
        return new Booking(created.bookingId(), room.shard());
    }

    /** {@link #book}, approved by the receptionist the same day. */
    private Booking confirmed(Room room, String customerId, LocalDate checkOut) {
        Booking booking = book(room, customerId, checkOut);
        approvals.approve(room.providerId(), booking.id());
        return booking;
    }

    private String status(Booking booking) {
        return jdbc.queryForObject("select status from " + booking.shard() + ".booking where booking_id = ?",
                String.class, booking.id());
    }

    /** The booking's CP events and its creation, as "sequence type", in order. */
    private List<String> events(Booking booking) {
        return jdbc.queryForList("select sequence || ' ' || event_type from " + booking.shard() + ".outbox_event "
                + "where booking_id = ? and (topic = ? or event_type = 'BOOKING_CREATED') order by id", String.class,
                booking.id(), CP);
    }

    private JsonNode cpEvent(Booking booking, String eventType) throws Exception {
        List<String> found = jdbc.queryForList("select envelope from " + booking.shard() + ".outbox_event "
                + "where booking_id = ? and topic = ? and event_type = ?", String.class, booking.id(), CP, eventType);
        assertThat(found).hasSize(1);
        return mapper.readTree(found.get(0));
    }

    private static JsonNode example(JsonNode examples, String type) {
        for (JsonNode e : examples) {
            if (e.path("envelope").path("type").asText().equals(type)) {
                return e.path("envelope");
            }
        }
        throw new AssertionError("no contract example for " + type);
    }

    /** Every key in the contract example is in ours, except providerName (#287 adds it) and a discount. */
    private static void assertHasKeysOf(JsonNode expected, JsonNode actual) {
        Set<String> missing = new TreeSet<>();
        collectMissing("", expected, actual, missing);
        missing.removeIf(path -> path.endsWith(".providerName"));
        missing.removeIf(path -> path.endsWith(".discount"));                   // optional; these bookings have none
        missing.removeIf(path -> path.endsWith(".releaseReference"));           // the release is pending here
        missing.removeIf(path -> path.startsWith("traceId"));                   // no trace context in this test
        assertThat(missing).isEmpty();
    }

    private static void collectMissing(String prefix, JsonNode expected, JsonNode actual, Set<String> missing) {
        for (Iterator<String> names = expected.fieldNames(); names.hasNext(); ) {
            String name = names.next();
            String path = prefix + name;
            if (!actual.has(name) || actual.get(name).isNull()) {
                missing.add(path);
            } else if (expected.get(name).isObject()) {
                collectMissing(path + ".", expected.get(name), actual.get(name), missing);
            }
        }
    }
}
