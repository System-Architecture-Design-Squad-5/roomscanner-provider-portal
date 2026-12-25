package com.roomscanner.pp.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.pp.booking.application.dto.BookingCommands;
import com.roomscanner.pp.booking.application.dto.BookingWorkflow;
import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.domain.ActorType;
import com.roomscanner.pp.booking.support.MutableClock;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorCode;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.CancelledBy;
import com.roomscanner.pp.common.types.DiscountType;
import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import com.roomscanner.pp.common.types.PaymentGateway;
import com.roomscanner.pp.common.types.PaymentMode;
import com.roomscanner.pp.common.types.PaymentState;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The receptionist's booking workflow (#198 lists and details, #265 archive) against a real PostgreSQL with both
 * country shards. Each test's provider has a branch in Vietnam and one in Singapore, so its bookings are in both
 * shards and every list is a merge of the two.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class BookingWorkflowIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    static final Instant START = Instant.parse("2027-04-01T03:00:00Z");
    static final MutableClock CLOCK = new MutableClock(START);
    static final LocalDate CHECK_IN = LocalDate.parse("2027-05-10");
    static final LocalDate CHECK_OUT = LocalDate.parse("2027-05-12");
    static final String PROVIDER = "X-Provider-Id";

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
    BookingWorkflowService workflow;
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
    JdbcTemplate jdbc;
    @Autowired
    MockMvc mvc;

    @Test
    void theNewestPendingBookingsComeFirstAcrossBothCountriesPageByPage() {
        Provider p = provider();
        Booked b1 = p.book(p.vn());
        Booked b2 = p.book(p.sg());
        Booked confirmed = p.book(p.vn());
        Booked b3 = p.book(p.sg());
        Booked b4 = p.book(p.vn());
        Booked b5 = p.book(p.sg());
        approvals.approve(p.id(), confirmed.id());
        provider().book(null);                                   // another provider's booking

        BookingWorkflow.Page first = workflow.list(p.id(), BookingWorkflow.Tab.PENDING_APPROVAL, null, 2, null);
        assertThat(ids(first)).containsExactly(b5.id(), b4.id());
        assertThat(first.pageInfo().hasMore()).isTrue();
        BookingWorkflow.Page second = workflow.list(p.id(), BookingWorkflow.Tab.PENDING_APPROVAL, null, 2,
                first.pageInfo().nextCursor());
        assertThat(ids(second)).containsExactly(b3.id(), b2.id());
        BookingWorkflow.Page last = workflow.list(p.id(), BookingWorkflow.Tab.PENDING_APPROVAL, null, 2,
                second.pageInfo().nextCursor());
        assertThat(ids(last)).containsExactly(b1.id());
        assertThat(last.pageInfo().hasMore()).isFalse();
        assertThat(last.pageInfo().nextCursor()).isNull();

        assertThat(ids(workflow.list(p.id(), BookingWorkflow.Tab.CONFIRMED, null, null, null)))
                .containsExactly(confirmed.id());
        BookingWorkflow.Row row = first.items().get(0);
        assertThat(row.bookingCode()).startsWith("RS-SG-");
        assertThat(row.branchName()).isEqualTo("Marina Stay");
        assertThat(row.roomName()).isEqualTo("Deluxe Double");
        assertThat(row.guestEmail()).isEqualTo("tim@example.com");
        assertThat(row.checkInDate()).isEqualTo(CHECK_IN);
        assertThat(row.payment().mode()).isEqualTo(PaymentMode.ESCROW);
    }

    @Test
    void aBranchFilterAndBadParametersAreHandled() {
        Provider p = provider();
        Booked vn1 = p.book(p.vn());
        p.book(p.sg());
        Booked vn2 = p.book(p.vn());

        BookingWorkflow.Page vnOnly = workflow.list(p.id(), null, p.vn().branchId(), 1, null);  // default tab
        assertThat(ids(vnOnly)).containsExactly(vn2.id());
        assertThat(ids(workflow.list(p.id(), null, p.vn().branchId(), 1, vnOnly.pageInfo().nextCursor())))
                .containsExactly(vn1.id());

        String cursor = vnOnly.pageInfo().nextCursor();
        assertFails(() -> workflow.list(p.id(), null, p.sg().branchId(), 1, cursor), CommonErrorCode.INVALID_CURSOR);
        assertFails(() -> workflow.list(p.id(), BookingWorkflow.Tab.CONFIRMED, p.vn().branchId(), 1, cursor),
                CommonErrorCode.INVALID_CURSOR);
        assertFails(() -> workflow.list(p.id(), null, null, 10, "not-a-cursor"), CommonErrorCode.INVALID_CURSOR);
        assertFails(() -> workflow.list(p.id(), null, null, 0, null), CommonErrorCode.VALIDATION_ERROR);
        assertFails(() -> workflow.list(p.id(), null, null, 51, null), CommonErrorCode.VALIDATION_ERROR);
    }

    @Test
    void theDetailShowsEverythingThePanelNeedsToItsOwnerOnly() {
        Provider p = provider();
        Booked booking = p.book(p.vn(), true);
        CLOCK.advance(Duration.ofMinutes(5));
        cancellations.cancelByReceptionist(p.id(), booking.id(), "Room under maintenance");

        BookingWorkflow.Detail detail = workflow.detail(p.id(), booking.id());

        assertThat(detail.bookingCode()).isEqualTo(booking.code());
        assertThat(detail.status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(detail.guest()).isEqualTo(new BookingWorkflow.Guest("tim@example.com", "+84901234567", "VN"));
        assertThat(detail.membership().tier()).isEqualTo(MembershipTier.PREMIUM);
        assertThat(detail.branchName()).isEqualTo("Riverside Homestay");
        assertThat(detail.specialRequest()).isEqualTo("Late arrival");
        assertThat(detail.priceBreakdown().nights()).isEqualTo(2);
        assertThat(detail.priceBreakdown().subtotal()).isEqualTo(Money.usd(5000));
        assertThat(detail.priceBreakdown().discount().name()).isEqualTo("Premium 15% Off");
        assertThat(detail.priceBreakdown().total()).isEqualTo(booking.total());
        assertThat(detail.payment().orderId()).isEqualTo("order-" + booking.quoteId());
        assertThat(detail.payment().originalPaymentReference()).isEqualTo("pi_" + booking.quoteId());
        assertThat(detail.cancellation().cancelledBy()).isEqualTo(CancelledBy.RECEPTIONIST);
        assertThat(detail.history()).extracting(BookingWorkflow.StatusChange::toStatus, BookingWorkflow.StatusChange::actor)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(BookingStatus.PENDING_APPROVAL, ActorType.CUSTOMER),
                        org.assertj.core.groups.Tuple.tuple(BookingStatus.CANCELLED, ActorType.RECEPTIONIST));

        assertFails(() -> workflow.detail(UUID.randomUUID(), booking.id()), CommonErrorCode.RESOURCE_NOT_FOUND);
        assertFails(() -> workflow.detail(p.id(), UUID.randomUUID()), CommonErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void finishedBookingsMoveToTheArchiveOnceAndNothingElseChanges() {
        Provider p = provider();
        Booked cancelled = p.book(p.vn());
        Booked completed = p.book(p.sg());
        Booked pending = p.book(p.vn());
        Booked othersCancelled = provider().book(null);
        cancellations.cancelByReceptionist(p.id(), cancelled.id(), null);
        jdbc.update("update shard_sg.booking set status = 'COMPLETED' where booking_id = ?", completed.id());
        Snapshot before = snapshot();

        assertThat(workflow.archive(p.id(), archive(cancelled, completed)).newlyArchived()).isEqualTo(2);
        assertThat(workflow.archive(p.id(), archive(cancelled, completed, cancelled)).newlyArchived()).isZero();

        assertThat(ids(workflow.list(p.id(), BookingWorkflow.Tab.ARCHIVED, null, null, null)))
                .containsExactly(completed.id(), cancelled.id());
        assertThat(workflow.list(p.id(), BookingWorkflow.Tab.CANCELLED, null, null, null).items()).isEmpty();
        assertThat(workflow.list(p.id(), BookingWorkflow.Tab.COMPLETED, null, null, null).items()).isEmpty();
        assertThat(workflow.counts(p.id(), null).tabs()).containsExactlyInAnyOrderEntriesOf(Map.of(
                BookingWorkflow.Tab.PENDING_APPROVAL, 1L, BookingWorkflow.Tab.CONFIRMED, 0L,
                BookingWorkflow.Tab.COMPLETED, 0L, BookingWorkflow.Tab.CANCELLED, 0L,
                BookingWorkflow.Tab.ARCHIVED, 2L));
        assertThat(workflow.detail(p.id(), cancelled.id()).archived()).isTrue();
        assertThat(snapshot().withoutArchiveFlags()).isEqualTo(before.withoutArchiveFlags());   // only the flag

        // All or nothing: a pending booking or someone else's in the selection archives none of it.
        cancellations.cancelByReceptionist(p.id(), pending.id(), null);
        Booked stillPending = p.book(p.sg());
        assertFails(() -> workflow.archive(p.id(), archive(pending, stillPending)), CommonErrorCode.STATE_CONFLICT);
        assertFails(() -> workflow.archive(p.id(), archive(pending, othersCancelled)),
                CommonErrorCode.RESOURCE_NOT_FOUND);
        assertThat(workflow.detail(p.id(), pending.id()).archived()).isFalse();
    }

    @Test
    void readingTheWorkflowChangesNothing() {
        Provider p = provider();
        Booked booking = p.book(p.vn());
        p.book(p.sg());
        Snapshot before = snapshot();

        workflow.list(p.id(), null, null, 1, null);
        workflow.counts(p.id(), p.vn().branchId());
        workflow.detail(p.id(), booking.id());

        assertThat(snapshot()).isEqualTo(before);
    }

    @Test
    void theReceptionistApiServesTheProvidersWorkflow() throws Exception {
        Provider p = provider();
        Booked booking = p.book(p.vn());
        String provider = p.id().toString();

        mvc.perform(get("/bookings")).andExpect(status().isUnauthorized());
        mvc.perform(get("/bookings").header(PROVIDER, provider).param("tab", "PENDING_APPROVAL").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].bookingCode").value(booking.code()))
                .andExpect(jsonPath("$.pageInfo.limit").value(5))
                .andExpect(jsonPath("$.pageInfo.hasMore").value(false))
                .andExpect(jsonPath("$.pageInfo.nextCursor").doesNotExist());
        mvc.perform(get("/bookings").header(PROVIDER, provider).param("tab", "SOMETHING"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mvc.perform(get("/bookings/counts").header(PROVIDER, provider))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tabs.PENDING_APPROVAL").value(1))
                .andExpect(jsonPath("$.tabs.ARCHIVED").value(0));
        mvc.perform(get("/bookings/{id}", booking.id()).header(PROVIDER, provider))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.priceBreakdown.total.amountMinor").value(booking.total().amountMinor()))
                .andExpect(jsonPath("$.cancellation").doesNotExist());
        mvc.perform(get("/bookings/{id}", booking.id()).header(PROVIDER, UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());

        mvc.perform(post("/bookings/archive").header(PROVIDER, provider).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingIds\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/bookings/archive").header(PROVIDER, provider).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingIds\":[\"" + booking.id() + "\"]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("STATE_CONFLICT"));
        cancellations.cancelByReceptionist(p.id(), booking.id(), null);
        mvc.perform(post("/bookings/archive").header(PROVIDER, provider).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingIds\":[\"" + booking.id() + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newlyArchived").value(1));
    }

    // ---------------------------------------------------------------------------------------------------------

    record Room(UUID roomId, UUID branchId) {
    }

    record Booked(UUID id, String code, UUID quoteId, Money total) {
    }

    /** A provider with a branch and room in Vietnam and in Singapore. */
    record Provider(UUID id, Room vn, Room sg, BookingWorkflowIT test) {

        /** A pending ESCROW booking of one room, made one minute after the previous one. */
        Booked book(Room room) {
            return book(room, false);
        }

        Booked book(Room room, boolean premium) {
            return test.book(room == null ? vn : room, premium);
        }
    }

    private Provider provider() {
        UUID providerId = UUID.randomUUID();
        return new Provider(providerId, room(providerId, "Riverside Homestay", "VN", "Asia/Ho_Chi_Minh"),
                room(providerId, "Marina Stay", "SG", "Asia/Singapore"), this);
    }

    private Room room(UUID providerId, String branchName, String country, String zone) {
        CatalogueEvents.Branch branch = new CatalogueEvents.Branch(UUID.randomUUID(), providerId, branchName,
                "1 Main Street", "Somewhere", country, zone, null, LocalTime.of(14, 0), LocalTime.of(12, 0));
        CatalogueEvents.Room room = new CatalogueEvents.Room(UUID.randomUUID(), branch.branchId(), country,
                "Deluxe Double", 2, 50, Money.usd(2500));
        replicas.applyBranch(branch);
        replicas.applyRoom(room, false);
        return new Room(room.roomId(), branch.branchId());
    }

    private Booked book(Room room, boolean premium) {
        CLOCK.advance(Duration.ofMinutes(1));                    // each booking is newer than the last
        QuoteHolds.Membership membership = premium
                ? new QuoteHolds.Membership(MembershipTier.PREMIUM, MembershipStatus.ACTIVE,
                        Instant.parse("2027-12-31T00:00:00Z"))
                : new QuoteHolds.Membership(MembershipTier.STANDARD, MembershipStatus.NONE, null);
        QuoteHolds.Discount discount = premium ? new QuoteHolds.Discount(UUID.randomUUID(), "Premium 15% Off",
                DiscountType.PERCENTAGE, 15, Money.usd(750)) : null;
        String customer = "cust-" + UUID.randomUUID();
        QuoteHolds.Held quote = holds.placeHold(new QuoteHolds.Place(QuoteHoldService.quoteIdFor("CP",
                UUID.randomUUID()), "CP", customer, room.roomId(), CHECK_IN, CHECK_OUT, 1, 2, 0, PaymentMode.ESCROW,
                membership, Money.usd(2500), discount, "acct_test"));
        String ref = quote.quoteId().toString();
        BookingCommands.Created created = bookings.createBooking(new BookingCommands.Create("CP", quote.quoteId(),
                new BookingCommands.Customer(customer, "tim@example.com", "+84901234567", "VN"), membership,
                room.roomId(), CHECK_IN, CHECK_OUT, 1, 2, 0,
                new BookingCommands.Payment(PaymentMode.ESCROW, PaymentGateway.STRIPE_SANDBOX, "order-" + ref,
                        "pi_" + ref, "ch_" + ref, PaymentState.CAPTURED_HELD, quote.total(), CLOCK.instant()),
                "Late arrival"));
        return new Booked(created.bookingId(), created.bookingCode(), quote.quoteId(), quote.total());
    }

    private static BookingWorkflow.ArchiveRequest archive(Booked... selection) {
        return new BookingWorkflow.ArchiveRequest(java.util.Arrays.stream(selection).map(Booked::id).toList());
    }

    private static List<UUID> ids(BookingWorkflow.Page page) {
        return page.items().stream().map(BookingWorkflow.Row::bookingId).toList();
    }

    private static void assertFails(Supplier<?> call, ErrorCode expected) {
        assertThatThrownBy(call::get).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(expected));
    }

    /** Every booking, payment and inventory row in both shards, as text. */
    record Snapshot(List<String> bookings, List<String> payments, List<String> nights) {

        Snapshot withoutArchiveFlags() {
            return new Snapshot(bookings.stream().map(row -> row.replaceAll("archived_from_workflow=\\w+", ""))
                    .toList(), payments, nights);
        }
    }

    private Snapshot snapshot() {
        return new Snapshot(rows("booking", "booking_id"), rows("payment", "quote_id"),
                rows("room_night_inventory", "room_id, stay_date"));
    }

    private List<String> rows(String table, String order) {
        return List.of("shard_vn", "shard_sg").stream()
                .flatMap(shard -> jdbc.queryForList("select * from " + shard + "." + table + " order by " + order)
                        .stream().map(Object::toString))
                .toList();
    }
}
