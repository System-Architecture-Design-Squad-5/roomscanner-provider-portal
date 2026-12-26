package com.roomscanner.pp.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.booking.application.dto.BookingCommands;
import com.roomscanner.pp.booking.application.dto.BookingDecisions;
import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.integration.EscrowTransfers;
import com.roomscanner.pp.booking.integration.OutboxSender;
import com.roomscanner.pp.booking.support.MutableClock;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.EscrowReleaseStatus;
import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import com.roomscanner.pp.common.types.PaymentGateway;
import com.roomscanner.pp.common.types.PaymentMode;
import com.roomscanner.pp.common.types.PaymentState;
import java.io.File;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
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
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Booking events through the outbox (#266) against a real PostgreSQL: each change queues its events in its own
 * transaction, numbered per booking; approval attempts the escrow release outside any transaction and queues
 * {@code BOOKING_CONFIRMED} once, or not at all if a cancellation won; the relay sends in order, one instance at a
 * time, and keeps an event that Kafka didn't take. Kafka itself is mocked here; {@code OutboxKafkaIT} uses a real
 * broker.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class BookingOutboxIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    static final Instant BOOKED_AT = Instant.parse("2027-04-01T03:00:00Z");
    static final MutableClock CLOCK = new MutableClock(BOOKED_AT);
    static final LocalDate CHECK_IN = LocalDate.parse("2027-04-10");
    static final LocalDate CHECK_OUT = LocalDate.parse("2027-04-12");
    static final String CP = "rs.booking.events.v1";
    static final String INTERNAL = "pp.booking.events.v1";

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

    @Autowired
    ApprovalService approvals;
    @Autowired
    CancellationService cancellations;
    @Autowired
    BookingService bookings;
    @Autowired
    QuoteHoldService holds;
    @Autowired
    CatalogueReplicaService replicas;
    @Autowired
    OutboxRelay relay;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    DataSource dataSource;
    @Autowired
    ObjectMapper mapper;

    @BeforeEach
    void pendingReleases() {
        when(transfers.release(any())).thenReturn(EscrowTransfers.Result.pending());
    }

    @Test
    void aNewBookingQueuesOnlyTheInternalEvent() throws Exception {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-1");

        List<Row> rows = rows(booking.bookingId());
        assertThat(rows).extracting(Row::describe).containsExactly("1 " + INTERNAL + " BOOKING_CREATED");
        Row created = rows.get(0);
        assertThat(created.key()).isEqualTo(booking.bookingId().toString());
        JsonNode envelope = created.envelope();
        assertThat(envelope.path("correlationId").asText()).isEqualTo(booking.bookingId().toString());
        assertThat(envelope.path("type").asText()).isEqualTo("BOOKING_CREATED");
        JsonNode payload = envelope.path("payload");
        assertThat(payload.path("roomId").asText()).isEqualTo(room.roomId().toString());
        assertThat(payload.path("country").asText()).isEqualTo("VN");
        assertThat(payload.path("checkInDate").asText()).isEqualTo("2027-04-10");
        assertThat(payload.path("quantity").asInt()).isEqualTo(1);
    }

    @Test
    void aCancellationQueuesItForCpAndInternallyUnderOneSequenceNumber() throws Exception {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-2");

        cancellations.cancelByCustomer(new BookingDecisions.CustomerCancel("CP", booking.bookingId(), "cust-2",
                "Change of travel plans"));

        assertThat(rows(booking.bookingId())).extracting(Row::describe).containsExactly(
                "1 " + INTERNAL + " BOOKING_CREATED", "2 " + CP + " BOOKING_CANCELLED",
                "2 " + INTERNAL + " BOOKING_CANCELLED");
        JsonNode payload = cpEvent(booking.bookingId(), "BOOKING_CANCELLED").path("payload");
        assertThat(payload.path("sequence").asInt()).isEqualTo(2);
        assertThat(payload.path("booking").path("status").asText()).isEqualTo("CANCELLED");
        assertThat(payload.path("booking").path("cancellation").path("cancelledBy").asText()).isEqualTo("CUSTOMER");
        assertThat(payload.path("booking").path("cancellation").path("reason").asText())
                .isEqualTo("Change of travel plans");
        assertThat(payload.path("booking").path("payment").path("escrowStatus").asText()).isEqualTo("HELD");
        assertThat(payload.path("booking").path("payment").path("returnPaymentStatus").asText())
                .isEqualTo("PENDING");
        JsonNode email = payload.path("emailData");
        assertThat(email.path("branchAddress").asText()).isEqualTo("1 Main Street, Hoi An, VN");
        assertThat(email.path("checkInTime").asText()).isEqualTo("14:00");
        assertThat(email.path("total").path("amountMinor").asLong()).isEqualTo(5000);
    }

    @Test
    void approvalAttemptsTheReleaseOutsideAnyTransactionAndConfirmsOnce() throws Exception {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-3");
        AtomicBoolean inTransaction = new AtomicBoolean(true);
        AtomicReference<EscrowTransfers.Release> asked = new AtomicReference<>();
        when(transfers.release(any())).thenAnswer(call -> {
            inTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            asked.set(call.getArgument(0));
            return EscrowTransfers.Result.pending();
        });

        BookingDecisions.Outcome outcome = approvals.approve(room.providerId(), booking.bookingId());

        assertThat(inTransaction).isFalse();
        EscrowTransfers.Release release = asked.get();
        assertThat(release.idempotencyKey()).isEqualTo(booking.bookingId() + ":release");
        assertThat(release.chargeReference()).startsWith("ch_");
        assertThat(release.amountMinor()).isEqualTo(5000);
        assertThat(release.destinationAccount()).isEqualTo("acct_test");
        assertThat(outcome.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(outcome.payment().escrowStatus()).isEqualTo(EscrowReleaseStatus.RELEASE_PENDING);

        JsonNode payload = cpEvent(booking.bookingId(), "BOOKING_CONFIRMED").path("payload");
        assertThat(payload.path("sequence").asInt()).isEqualTo(2);
        assertThat(payload.path("booking").path("payment").path("escrowStatus").asText())
                .isEqualTo("RELEASE_PENDING");
        assertThat(payload.path("booking").has("releaseReference")).isFalse();
        assertThat(payload.path("emailData").path("roomName").asText()).isEqualTo("Deluxe Double");

        // Completing it again, or the recovery job, never confirms twice.
        approvals.completeApproval("shard_vn", booking.bookingId());
        CLOCK.set(BOOKED_AT.plus(Duration.ofHours(1)));
        approvals.recoverApprovals();
        assertThat(rows(booking.bookingId())).extracting(Row::describe).containsExactly(
                "1 " + INTERNAL + " BOOKING_CREATED", "2 " + CP + " BOOKING_CONFIRMED");
    }

    @Test
    void aReleaseThatWentThroughIsRecordedAndReportedInTheConfirmation() throws Exception {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-4");
        when(transfers.release(any())).thenReturn(
                new EscrowTransfers.Result(EscrowReleaseStatus.RELEASED, "tr_test_4", null));

        BookingDecisions.Outcome outcome = approvals.approve(room.providerId(), booking.bookingId());

        assertThat(outcome.payment().escrowStatus()).isEqualTo(EscrowReleaseStatus.RELEASED);
        assertThat(payment(booking.bookingId())).containsEntry("escrow_status", "RELEASED")
                .containsEntry("release_reference", "tr_test_4");
        JsonNode payment = cpEvent(booking.bookingId(), "BOOKING_CONFIRMED").path("payload").path("booking")
                .path("payment");
        assertThat(payment.path("escrowStatus").asText()).isEqualTo("RELEASED");
        assertThat(payment.path("releaseReference").asText()).isEqualTo("tr_test_4");

        // A release no longer pending isn't attempted again.
        clearInvocations(transfers);
        approvals.completeApproval("shard_vn", booking.bookingId());
        verify(transfers, never()).release(any());
    }

    @Test
    void aGatewayErrorLeavesTheReleasePendingAndStillConfirms() throws Exception {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-5");
        when(transfers.release(any())).thenThrow(new IllegalStateException("gateway timed out"));

        BookingDecisions.Outcome outcome = approvals.approve(room.providerId(), booking.bookingId());

        assertThat(outcome.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(payment(booking.bookingId())).containsEntry("escrow_status", "RELEASE_PENDING");
        assertThat(cpEvent(booking.bookingId(), "BOOKING_CONFIRMED").path("payload").path("booking")
                .path("payment").path("escrowStatus").asText()).isEqualTo("RELEASE_PENDING");
    }

    @Test
    void aCancellationDuringTheReleaseWinsAndNoConfirmationIsSent() throws Exception {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-6");
        when(transfers.release(any())).thenAnswer(call -> {
            // The receptionist cancels while the transfer is in flight (PP-05 "Approval and release race").
            cancellations.cancelByReceptionist(room.providerId(), booking.bookingId(), "Overbooked");
            return new EscrowTransfers.Result(EscrowReleaseStatus.RELEASED, "tr_test_6", null);
        });

        BookingDecisions.Outcome outcome = approvals.approve(room.providerId(), booking.bookingId());

        assertThat(outcome.status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(rows(booking.bookingId())).extracting(Row::describe).containsExactly(
                "1 " + INTERNAL + " BOOKING_CREATED", "2 " + CP + " BOOKING_CANCELLED",
                "2 " + INTERNAL + " BOOKING_CANCELLED");
        // The transfer's result is still recorded, for the refund to reverse (#243).
        assertThat(payment(booking.bookingId())).containsEntry("escrow_status", "RELEASED")
                .containsEntry("release_reference", "tr_test_6");
    }

    @Test
    void anApprovalInterruptedBeforeItsConfirmationIsCompletedByTheRecoveryJob() throws Exception {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-7");
        when(transfers.release(any())).thenThrow(new InstanceDied());
        assertThatThrownBy(() -> approvals.approve(room.providerId(), booking.bookingId()))
                .isInstanceOf(InstanceDied.class);
        assertThat(statusOf(booking)).isEqualTo("CONFIRMED");                   // Tx 1 committed
        assertThat(rows(booking.bookingId())).hasSize(1);                       // no confirmation yet

        doReturn(EscrowTransfers.Result.pending()).when(transfers).release(any());   // when() would call it
        CLOCK.set(BOOKED_AT.plusSeconds(30));
        assertThat(approvals.recoverApprovals()).isZero();                      // too recent: the request may still run
        CLOCK.set(BOOKED_AT.plus(Duration.ofMinutes(2)));
        assertThat(approvals.recoverApprovals()).isEqualTo(1);
        assertThat(approvals.recoverApprovals()).isZero();

        assertThat(rows(booking.bookingId())).extracting(Row::describe).containsExactly(
                "1 " + INTERNAL + " BOOKING_CREATED", "2 " + CP + " BOOKING_CONFIRMED");
    }

    @Test
    void bookingsConfirmedBeforeTheOutboxExistedAreNotAnnouncedAgain() throws Exception {
        Room room = room();
        BookingCommands.Created old = book(room, "cust-13");
        // confirmed two days ago, before V6: no BOOKING_CONFIRMED row, and nothing to recover
        jdbc.update("update shard_vn.booking set status = 'CONFIRMED', updated_at = ? where booking_id = ?",
                java.sql.Timestamp.from(BOOKED_AT.minus(Duration.ofDays(2))), old.bookingId());
        CLOCK.set(BOOKED_AT.plus(Duration.ofMinutes(5)));

        approvals.recoverApprovals();

        assertThat(rows(old.bookingId())).extracting(Row::describe)
                .containsExactly("1 " + INTERNAL + " BOOKING_CREATED");
    }

    @Test
    void aRejectedChangeQueuesNothing() throws Exception {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-8");

        assertThatThrownBy(() -> approvals.approve(UUID.randomUUID(), booking.bookingId()))
                .isInstanceOf(ApiException.class);
        CLOCK.set(LocalDate.parse("2027-04-10").atStartOfDay().toInstant(java.time.ZoneOffset.UTC));
        assertThatThrownBy(() -> cancellations.cancelByCustomer(new BookingDecisions.CustomerCancel("CP",
                booking.bookingId(), "cust-8", null))).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode().code()).isEqualTo("CANCELLATION_WINDOW_CLOSED"));

        assertThat(rows(booking.bookingId())).extracting(Row::describe)
                .containsExactly("1 " + INTERNAL + " BOOKING_CREATED");
    }

    @Test
    void theRelaySendsInOrderKeepsAFailedEventInPlaceAndResumes() throws Exception {
        publishEverythingQueuedSoFar();
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-9");
        cancellations.cancelByReceptionist(room.providerId(), booking.bookingId(), "Overbooked");
        String key = booking.bookingId().toString();
        doThrow(new OutboxSender.SendFailedException("TimeoutException: broker down", null))
                .doNothing().when(sender).send(eq(CP), eq(key), anyString());

        assertThat(relay.relay("shard_vn")).isEqualTo(1);                      // stops at the failed event
        List<Row> rows = rows(booking.bookingId());
        assertThat(rows.get(0).published()).isTrue();
        assertThat(rows.get(1).published()).isFalse();
        assertThat(rows.get(1).attempts()).isEqualTo(1);
        assertThat(rows.get(1).lastError()).contains("broker down");
        assertThat(rows.get(2).published()).isFalse();                         // nothing overtakes it

        assertThat(relay.relay("shard_vn")).isEqualTo(2);
        assertThat(rows(booking.bookingId())).allMatch(Row::published);
        assertThat(relay.relay("shard_vn")).isZero();

        ArgumentCaptor<String> value = ArgumentCaptor.forClass(String.class);
        InOrder order = inOrder(sender);
        order.verify(sender).send(eq(INTERNAL), eq(key), value.capture());     // created
        order.verify(sender, org.mockito.Mockito.times(2)).send(eq(CP), eq(key), value.capture());
        order.verify(sender).send(eq(INTERNAL), eq(key), value.capture());     // cancelled
        assertThat(value.getAllValues()).extracting(v -> mapper.readTree(v).path("type").asText())
                .containsExactly("BOOKING_CREATED", "BOOKING_CANCELLED", "BOOKING_CANCELLED", "BOOKING_CANCELLED");
    }

    @Test
    void onlyOneInstanceRelaysAShardAtATime() throws Exception {
        publishEverythingQueuedSoFar();
        Room room = room();
        book(room, "cust-10");
        clearInvocations(sender);

        try (Connection other = dataSource.getConnection()) {                  // "the other instance"
            other.setAutoCommit(false);
            try (Statement lock = other.createStatement();
                 ResultSet got = lock.executeQuery(
                         "select pg_try_advisory_xact_lock(" + OutboxRelay.lockKey("shard_vn") + ")")) {
                assertThat(got.next() && got.getBoolean(1)).isTrue();
            }
            assertThat(relay.relay("shard_vn")).isZero();
            verify(sender, never()).send(anyString(), anyString(), anyString());
            other.rollback();                                                  // it finishes (or dies)
        }
        assertThat(relay.relay("shard_vn")).isEqualTo(1);
    }

    @Test
    void cpEventsCarryEveryFieldOfTheContractExamples() throws Exception {
        Room room = room();
        BookingCommands.Created confirmed = book(room, "cust-11");
        when(transfers.release(any())).thenReturn(
                new EscrowTransfers.Result(EscrowReleaseStatus.RELEASED, "tr_test_11", null));
        approvals.approve(room.providerId(), confirmed.bookingId());
        BookingCommands.Created cancelled = book(room, "cust-12");
        cancellations.cancelByCustomer(new BookingDecisions.CustomerCancel("CP", cancelled.bookingId(), "cust-12",
                "Change of travel plans"));

        JsonNode examples = mapper.readTree(new File("../common/src/test/resources/contract/asyncapi-examples.json"));
        assertHasKeysOf(example(examples, "BOOKING_CONFIRMED"), cpEvent(confirmed.bookingId(), "BOOKING_CONFIRMED"));
        assertHasKeysOf(example(examples, "BOOKING_CANCELLED"), cpEvent(cancelled.bookingId(), "BOOKING_CANCELLED"));
    }

    // ---------------------------------------------------------------------------------------------------------

    record Room(UUID roomId, UUID providerId) {
    }

    /** Stands for the instance stopping mid-approval: an Error, which approval doesn't catch. */
    static class InstanceDied extends Error {
    }

    record Row(int sequence, String topic, String eventType, String key, JsonNode envelope, boolean published,
               int attempts, String lastError) {

        String describe() {
            return sequence + " " + topic + " " + eventType;
        }
    }

    /** A room with 5 units at 25 USD a night, at a branch in Vietnam owned by a new provider. */
    private Room room() {
        CatalogueEvents.Branch branch = new CatalogueEvents.Branch(UUID.randomUUID(), UUID.randomUUID(),
                "Riverside Homestay", "1 Main Street", "Hoi An", "VN", "Asia/Ho_Chi_Minh", "+842353861234",
                LocalTime.of(14, 0), LocalTime.of(12, 0));
        CatalogueEvents.Room room = new CatalogueEvents.Room(UUID.randomUUID(), branch.branchId(), "VN",
                "Deluxe Double", 2, 5, Money.usd(2500));
        replicas.applyBranch(branch);
        replicas.applyRoom(room, false);
        return new Room(room.roomId(), branch.providerId());
    }

    /** A {@code PENDING_APPROVAL} escrow booking of one room for two nights, made on 1 April. */
    private BookingCommands.Created book(Room room, String customerId) {
        CLOCK.set(BOOKED_AT);
        QuoteHolds.Membership standard = new QuoteHolds.Membership(MembershipTier.STANDARD, MembershipStatus.NONE,
                null);
        QuoteHolds.Held quote = holds.placeHold(new QuoteHolds.Place(QuoteHoldService.quoteIdFor("CP",
                UUID.randomUUID()), "CP", customerId, room.roomId(), CHECK_IN, CHECK_OUT, 1, 2, 0,
                PaymentMode.ESCROW, standard, Money.usd(2500), null, "acct_test"));
        String ref = quote.quoteId().toString();
        BookingCommands.Payment payment = new BookingCommands.Payment(PaymentMode.ESCROW,
                PaymentGateway.STRIPE_SANDBOX, "order-" + ref, "pi_" + ref, "ch_" + ref, PaymentState.CAPTURED_HELD,
                quote.total(), BOOKED_AT);
        return bookings.createBooking(new BookingCommands.Create("CP", quote.quoteId(),
                new BookingCommands.Customer(customerId, "tim@example.com", "+84901234567", "VN"), standard,
                room.roomId(), CHECK_IN, CHECK_OUT, 1, 2, 0, payment, null));
    }

    private List<Row> rows(UUID bookingId) {
        return jdbc.query("select sequence, topic, event_type, message_key, envelope, published_at, attempts, "
                + "last_error from shard_vn.outbox_event where booking_id = ? order by id", (rs, i) -> {
                    try {
                        return new Row(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4),
                                mapper.readTree(rs.getString(5)), rs.getTimestamp(6) != null, rs.getInt(7),
                                rs.getString(8));
                    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                        throw new IllegalStateException(e);
                    }
                }, bookingId);
    }

    private JsonNode cpEvent(UUID bookingId, String eventType) {
        List<Row> found = rows(bookingId).stream()
                .filter(r -> r.topic().equals(CP) && r.eventType().equals(eventType)).toList();
        assertThat(found).hasSize(1);
        return found.get(0).envelope();
    }

    private Map<String, Object> payment(UUID bookingId) {
        return jdbc.queryForMap("select p.escrow_status, p.release_reference from shard_vn.payment p "
                + "join shard_vn.booking b on b.quote_id = p.quote_id where b.booking_id = ?", bookingId);
    }

    private String statusOf(BookingCommands.Created booking) {
        return jdbc.queryForObject("select status from shard_vn.booking where booking_id = ?", String.class,
                booking.bookingId());
    }

    private void publishEverythingQueuedSoFar() {
        jdbc.update("update shard_vn.outbox_event set published_at = now() where published_at is null");
        jdbc.update("update shard_sg.outbox_event set published_at = now() where published_at is null");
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
