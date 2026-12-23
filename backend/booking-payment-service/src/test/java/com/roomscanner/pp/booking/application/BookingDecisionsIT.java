package com.roomscanner.pp.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.pp.booking.application.dto.BookingCommands;
import com.roomscanner.pp.booking.application.dto.BookingDecisions;
import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.support.MutableClock;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorCode;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.BookingStatus;
import com.roomscanner.pp.common.types.CancelledBy;
import com.roomscanner.pp.common.types.EscrowReleaseStatus;
import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import com.roomscanner.pp.common.types.PaymentGateway;
import com.roomscanner.pp.common.types.PaymentMode;
import com.roomscanner.pp.common.types.PaymentState;
import com.roomscanner.pp.common.types.ReturnPaymentStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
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
 * Approval and cancellation (#203) against a real PostgreSQL: only the receptionist approves, each actor cancels
 * within its own D-08 window (judged by the branch's local date), cancelling gives the rooms back exactly once,
 * and nobody can act on a booking that isn't theirs or that is already cancelled or completed.
 *
 * <p>Every stay is 10-12 April 2027 at a branch in Asia/Ho_Chi_Minh (UTC+7): customers can cancel until 9 April,
 * receptionists until 11 April.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class BookingDecisionsIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    static final Instant BOOKED_AT = Instant.parse("2027-04-01T03:00:00Z");
    static final MutableClock CLOCK = new MutableClock(BOOKED_AT);
    static final ZoneId BRANCH_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    static final LocalDate CHECK_IN = LocalDate.parse("2027-04-10");
    static final LocalDate CHECK_OUT = LocalDate.parse("2027-04-12");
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
    void theReceptionistApprovesAPendingBookingOnce() {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-1", PaymentMode.ESCROW);

        BookingDecisions.Outcome approved = approvals.approve(room.providerId(), booking.bookingId());

        assertThat(approved.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(approved.cancellation()).isNull();
        assertThat(approved.payment().escrowStatus()).isEqualTo(EscrowReleaseStatus.RELEASE_PENDING);
        assertThat(approved.payment().returnPaymentStatus()).isEqualTo(ReturnPaymentStatus.NOT_REQUIRED);
        assertThat(history(booking.bookingId())).containsExactly("PENDING_APPROVAL by CUSTOMER",
                "CONFIRMED by RECEPTIONIST");
        assertThat(reserved(room)).containsExactly(1, 1);               // approval doesn't touch the rooms

        assertFails(() -> approvals.approve(room.providerId(), booking.bookingId()), CommonErrorCode.STATE_CONFLICT);
    }

    @Test
    void anotherProviderCanNeitherApproveNorCancel() {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-2", PaymentMode.ESCROW);
        UUID otherProvider = UUID.randomUUID();

        assertFails(() -> approvals.approve(otherProvider, booking.bookingId()), CommonErrorCode.RESOURCE_NOT_FOUND);
        assertFails(() -> cancellations.cancelByReceptionist(otherProvider, booking.bookingId(), null),
                CommonErrorCode.RESOURCE_NOT_FOUND);
        assertFails(() -> approvals.approve(room.providerId(), UUID.randomUUID()),
                CommonErrorCode.RESOURCE_NOT_FOUND);

        assertThat(statusOf(booking)).isEqualTo("PENDING_APPROVAL");
        assertThat(reserved(room)).containsExactly(1, 1);
    }

    @Test
    void aCustomerCancelsUntilTheDayBeforeCheckInInTheBranchsTimeZone() {
        Room room = room();
        BookingCommands.Created early = book(room, "cust-3", PaymentMode.ESCROW);
        BookingCommands.Created late = book(room, "cust-4", PaymentMode.ESCROW);

        CLOCK.set(local(CHECK_IN.minusDays(1), LocalTime.of(23, 59)));         // 9 April, 23:59 at the branch
        BookingDecisions.Outcome cancelled = cancellations.cancelByCustomer(customerCancel(early, "cust-3"));

        assertThat(cancelled.status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(cancelled.cancellation()).isEqualTo(new BookingDecisions.Cancellation(CancelledBy.CUSTOMER,
                "Change of travel plans", CLOCK.instant()));
        assertThat(cancelled.payment().escrowStatus()).isEqualTo(EscrowReleaseStatus.HELD); // the refund is #243
        assertThat(cancelled.payment().returnPaymentStatus()).isEqualTo(ReturnPaymentStatus.PENDING);
        assertThat(reserved(room)).containsExactly(1, 1);                         // only late's room is left
        assertThat(holds.availableQuantity(room.roomId(), CHECK_IN, CHECK_OUT)).isEqualTo(4);

        // 10 April 00:00 at the branch is still 9 April in UTC: the branch's date decides.
        CLOCK.set(local(CHECK_IN, LocalTime.MIDNIGHT));
        assertThat(CLOCK.instant().toString()).startsWith("2027-04-09");
        assertThatThrownBy(() -> cancellations.cancelByCustomer(customerCancel(late, "cust-4")))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(BookingErrorCode.CANCELLATION_WINDOW_CLOSED);
                    assertThat(e.toApiError("r", Instant.EPOCH).getExtensions())
                            .containsEntry("lastCancellationDate", "2027-04-09");
                });
        assertThat(statusOf(late)).isEqualTo("PENDING_APPROVAL");
        assertThat(reserved(room)).containsExactly(1, 1);
    }

    @Test
    void theReceptionistCancelsUntilTheDayBeforeCheckout() {
        Room room = room();
        BookingCommands.Created onCheckInDay = book(room, "cust-5", PaymentMode.ESCROW);
        BookingCommands.Created lastDay = book(room, "cust-6", PaymentMode.ESCROW);
        BookingCommands.Created onCheckoutDay = book(room, "cust-7", PaymentMode.ESCROW);
        approvals.approve(room.providerId(), onCheckInDay.bookingId());

        CLOCK.set(local(CHECK_IN, LocalTime.of(10, 0)));        // too late for the customer, not the receptionist
        assertFails(() -> cancellations.cancelByCustomer(customerCancel(onCheckInDay, "cust-5")),
                BookingErrorCode.CANCELLATION_WINDOW_CLOSED);
        BookingDecisions.Outcome cancelled = cancellations.cancelByReceptionist(room.providerId(),
                onCheckInDay.bookingId(), "Room under maintenance");
        assertThat(cancelled.cancellation().cancelledBy()).isEqualTo(CancelledBy.RECEPTIONIST);
        assertThat(cancelled.cancellation().reason()).isEqualTo("Room under maintenance");
        assertThat(cancelled.payment().escrowStatus()).isEqualTo(EscrowReleaseStatus.RELEASE_PENDING);
        assertThat(cancelled.payment().returnPaymentStatus()).isEqualTo(ReturnPaymentStatus.PENDING);

        CLOCK.set(local(CHECK_OUT.minusDays(1), LocalTime.of(23, 59)));
        assertThat(cancellations.cancelByReceptionist(room.providerId(), lastDay.bookingId(), null).status())
                .isEqualTo(BookingStatus.CANCELLED);

        CLOCK.set(local(CHECK_OUT, LocalTime.MIDNIGHT));
        assertFails(() -> cancellations.cancelByReceptionist(room.providerId(), onCheckoutDay.bookingId(), null),
                BookingErrorCode.CANCELLATION_WINDOW_CLOSED);

        assertThat(reserved(room)).containsExactly(1, 1);                   // only onCheckoutDay's room
        assertThat(history(onCheckInDay.bookingId())).containsExactly("PENDING_APPROVAL by CUSTOMER",
                "CONFIRMED by RECEPTIONIST", "CANCELLED by RECEPTIONIST");
    }

    @Test
    void onlyTheCustomerWhoBookedThroughTheSamePortalCanCancel() {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-8", PaymentMode.ESCROW);

        assertFails(() -> cancellations.cancelByCustomer(customerCancel(booking, "someone-else")),
                CommonErrorCode.RESOURCE_NOT_FOUND);
        assertFails(() -> cancellations.cancelByCustomer(new BookingDecisions.CustomerCancel("PMS-7",
                booking.bookingId(), "cust-8", null)), CommonErrorCode.RESOURCE_NOT_FOUND);
        assertFails(() -> cancellations.cancelByCustomer(new BookingDecisions.CustomerCancel("CP", null, "", null)),
                CommonErrorCode.VALIDATION_ERROR);
        assertFails(() -> cancellations.cancelByCustomer(new BookingDecisions.CustomerCancel("CP",
                booking.bookingId(), "cust-8", "x".repeat(501))), CommonErrorCode.VALIDATION_ERROR);

        assertThat(statusOf(booking)).isEqualTo("PENDING_APPROVAL");
    }

    @Test
    void cancelledAndCompletedBookingsAreFinalAndRoomsAreGivenBackOnce() {
        Room room = room();
        BookingCommands.Created cancelled = book(room, "cust-9", PaymentMode.ESCROW);
        BookingCommands.Created completed = book(room, "cust-10", PaymentMode.ESCROW);
        CLOCK.set(local(CHECK_IN.minusDays(3), LocalTime.NOON));
        cancellations.cancelByCustomer(customerCancel(cancelled, "cust-9"));

        assertFails(() -> cancellations.cancelByCustomer(customerCancel(cancelled, "cust-9")),
                CommonErrorCode.STATE_CONFLICT);
        assertFails(() -> cancellations.cancelByReceptionist(room.providerId(), cancelled.bookingId(), null),
                CommonErrorCode.STATE_CONFLICT);
        assertFails(() -> approvals.approve(room.providerId(), cancelled.bookingId()),
                CommonErrorCode.STATE_CONFLICT);
        assertThat(reserved(room)).containsExactly(1, 1);                  // released once, not three times

        jdbc.update("update shard_vn.booking set status = 'COMPLETED' where booking_id = ?", completed.bookingId());
        assertFails(() -> cancellations.cancelByReceptionist(room.providerId(), completed.bookingId(), null),
                CommonErrorCode.STATE_CONFLICT);
        assertFails(() -> approvals.approve(room.providerId(), completed.bookingId()),
                CommonErrorCode.STATE_CONFLICT);
        assertThat(reserved(room)).containsExactly(1, 1);
    }

    @Test
    void aSimulatedPaymentHasNothingToReturn() {
        Room room = room();
        BookingCommands.Created booking = book(room, "cust-11", PaymentMode.SIMULATED);
        CLOCK.set(local(CHECK_IN.minusDays(2), LocalTime.NOON));

        BookingDecisions.Outcome cancelled = cancellations.cancelByCustomer(customerCancel(booking, "cust-11"));

        assertThat(cancelled.payment().returnPaymentStatus()).isEqualTo(ReturnPaymentStatus.NOT_REQUIRED);
        assertThat(cancelled.payment().escrowStatus()).isNull();
    }

    @Test
    void theReceptionistApiApprovesAndCancelsTheProvidersOwnBookings() throws Exception {
        Room room = room();
        BookingCommands.Created first = book(room, "cust-12", PaymentMode.ESCROW);
        BookingCommands.Created second = book(room, "cust-13", PaymentMode.ESCROW);
        String provider = room.providerId().toString();
        CLOCK.set(local(CHECK_IN.minusDays(5), LocalTime.NOON));

        mvc.perform(post("/bookings/{id}/approve", first.bookingId()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/bookings/{id}/approve", first.bookingId()).header(PROVIDER, UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
        mvc.perform(post("/bookings/{id}/approve", first.bookingId()).header(PROVIDER, provider))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.bookingCode").value(first.bookingCode()))
                .andExpect(jsonPath("$.payment.escrowStatus").value("RELEASE_PENDING"))
                .andExpect(jsonPath("$.cancellation").doesNotExist());
        mvc.perform(post("/bookings/{id}/approve", first.bookingId()).header(PROVIDER, provider))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("STATE_CONFLICT"));

        mvc.perform(post("/bookings/{id}/cancel", first.bookingId()).header(PROVIDER, provider)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mvc.perform(post("/bookings/{id}/cancel", first.bookingId()).header(PROVIDER, provider)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Room under maintenance\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellation.cancelledBy").value("RECEPTIONIST"))
                .andExpect(jsonPath("$.cancellation.reason").value("Room under maintenance"))
                .andExpect(jsonPath("$.payment.returnPaymentStatus").value("PENDING"));
        mvc.perform(post("/bookings/{id}/cancel", second.bookingId()).header(PROVIDER, provider))   // no body
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancellation.cancelledBy").value("RECEPTIONIST"))
                .andExpect(jsonPath("$.cancellation.reason").doesNotExist());

        assertThat(reserved(room)).containsOnly(0);
    }

    // ---------------------------------------------------------------------------------------------------------

    record Room(UUID roomId, UUID providerId) {
    }

    /** A room with 5 units at a branch in Vietnam owned by a new provider. */
    private Room room() {
        CatalogueEvents.Branch branch = new CatalogueEvents.Branch(UUID.randomUUID(), UUID.randomUUID(),
                "Riverside Homestay", "1 Main Street", "Hoi An", "VN", BRANCH_ZONE.getId(), "+842353861234",
                LocalTime.of(14, 0), LocalTime.of(12, 0));
        CatalogueEvents.Room room = new CatalogueEvents.Room(UUID.randomUUID(), branch.branchId(), "VN",
                "Deluxe Double", 2, 5, Money.usd(2500));
        replicas.applyBranch(branch);
        replicas.applyRoom(room, false);
        return new Room(room.roomId(), branch.providerId());
    }

    /** A {@code PENDING_APPROVAL} booking of one room for 10-12 April, made on 1 April. */
    private BookingCommands.Created book(Room room, String customerId, PaymentMode mode) {
        CLOCK.set(BOOKED_AT);
        QuoteHolds.Membership standard = new QuoteHolds.Membership(MembershipTier.STANDARD, MembershipStatus.NONE,
                null);
        QuoteHolds.Held quote = holds.placeHold(new QuoteHolds.Place(QuoteHoldService.quoteIdFor("CP",
                UUID.randomUUID()), "CP", customerId, room.roomId(), CHECK_IN, CHECK_OUT, 1, 2, 0, mode, standard,
                Money.usd(2500), null, "acct_test"));
        String ref = quote.quoteId().toString();
        BookingCommands.Payment payment = mode == PaymentMode.SIMULATED
                ? new BookingCommands.Payment(mode, PaymentGateway.NONE, "order-" + ref, null, null,
                        PaymentState.SIMULATED_ISSUED, quote.total(), null)
                : new BookingCommands.Payment(mode, PaymentGateway.STRIPE_SANDBOX, "order-" + ref, "pi_" + ref,
                        "ch_" + ref, PaymentState.CAPTURED_HELD, quote.total(), BOOKED_AT);
        return bookings.createBooking(new BookingCommands.Create("CP", quote.quoteId(),
                new BookingCommands.Customer(customerId, "tim@example.com", "+84901234567", "VN"), standard,
                room.roomId(), CHECK_IN, CHECK_OUT, 1, 2, 0, payment, null));
    }

    private static BookingDecisions.CustomerCancel customerCancel(BookingCommands.Created booking,
                                                                  String customerId) {
        return new BookingDecisions.CustomerCancel("CP", booking.bookingId(), customerId, "Change of travel plans");
    }

    private static Instant local(LocalDate date, LocalTime time) {
        return date.atTime(time).atZone(BRANCH_ZONE).toInstant();
    }

    private static void assertFails(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(expected));
    }

    private String statusOf(BookingCommands.Created booking) {
        return jdbc.queryForObject("select status from shard_vn.booking where booking_id = ?", String.class,
                booking.bookingId());
    }

    private List<Integer> reserved(Room room) {
        return jdbc.queryForList("select reserved_quantity from shard_vn.room_night_inventory where room_id = ? "
                + "order by stay_date", Integer.class, room.roomId());
    }

    private List<String> history(UUID bookingId) {
        return jdbc.queryForList("select to_status || ' by ' || actor from shard_vn.booking_status_history "
                + "where booking_id = ? order by changed_at", String.class, bookingId);
    }
}
