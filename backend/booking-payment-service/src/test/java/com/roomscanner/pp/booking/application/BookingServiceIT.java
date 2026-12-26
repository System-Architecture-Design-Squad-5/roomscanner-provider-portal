package com.roomscanner.pp.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.pp.booking.application.dto.BookingCommands;
import com.roomscanner.pp.booking.application.dto.CatalogueEvents;
import com.roomscanner.pp.booking.application.dto.QuoteHolds;
import com.roomscanner.pp.booking.support.MutableClock;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorCode;
import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.BookingStatus;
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
import java.util.function.UnaryOperator;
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
 * CreateBooking against a real PostgreSQL (#202): one valid quote becomes one PENDING_APPROVAL booking in the same
 * transaction that turns its hold into reserved rooms; an expired or mismatched quote, too few guests or the wrong
 * amount reserves nothing; a resend returns the same booking; and a pending booking never expires.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class BookingServiceIT {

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
    BookingService bookings;
    @Autowired
    QuoteHoldService holds;
    @Autowired
    HoldExpiryWatcher watcher;
    @Autowired
    CatalogueReplicaService replicas;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void aValidQuoteBecomesOnePendingBookingWithItsRoomsReserved() {
        UUID room = room(5);
        QuoteHolds.Held quote = quote("cust-1", room, 2, 2, 1, premium());   // 2 nights, 2 rooms

        BookingCommands.Created booking = bookings.createBooking(bookingFor(quote, "cust-1", r -> r));

        assertThat(booking.replayed()).isFalse();
        assertThat(booking.status()).isEqualTo(BookingStatus.PENDING_APPROVAL);
        assertThat(booking.bookingCode()).matches("RS-VN-[2-9A-HJ-NP-Z]{5}");
        assertThat(booking.price().total()).isEqualTo(quote.total());
        assertThat(booking.reviewableFrom()).isEqualTo(APR_10);
        assertThat(booking.branchName()).isEqualTo("Riverside Homestay");
        assertThat(booking.providerId()).isNotNull();

        assertThat(quoteStatus(quote.quoteId())).isEqualTo("CONSUMED");
        assertThat(nights(room, "held_quantity")).containsExactly(0, 0);
        assertThat(nights(room, "reserved_quantity")).containsExactly(2, 2);
        assertThat(holds.availableQuantity(room, APR_10, APR_10.plusDays(2))).isEqualTo(3);  // the hold became it

        Map<String, Object> row = jdbc.queryForMap("select * from shard_vn.booking where booking_id = ?",
                booking.bookingId());
        assertThat(row).containsEntry("status", "PENDING_APPROVAL")
                .containsEntry("customer_email", "tim@example.com")
                .containsEntry("customer_phone", "+84901234567")
                .containsEntry("customer_country", "VN")
                .containsEntry("membership_tier", "PREMIUM")
                .containsEntry("membership_status", "ACTIVE")
                .containsEntry("special_request", "Late arrival");
        Map<String, Object> payment = jdbc.queryForMap("select * from shard_vn.payment where quote_id = ?",
                quote.quoteId());
        assertThat(payment).containsEntry("order_id", "order-" + quote.quoteId())
                .containsEntry("charge_reference", "ch_" + quote.quoteId())
                .containsEntry("escrow_status", "HELD")
                .containsEntry("return_payment_status", "NOT_REQUIRED");
        assertThat(jdbc.queryForObject("select count(*) from global.payment_binding where quote_id = ?",
                Integer.class, quote.quoteId())).isEqualTo(3);   // order, payment, charge
        assertThat(jdbc.queryForObject("select country from global.customer_booking_index where booking_id = ?",
                String.class, booking.bookingId())).isEqualTo("VN");
    }

    @Test
    void aPendingBookingNeverExpires() {
        UUID room = room(5);
        QuoteHolds.Held quote = quote("cust-2", room, 2, 1, 0, null);
        BookingCommands.Created booking = bookings.createBooking(bookingFor(quote, "cust-2", r -> r));

        CLOCK.advance(Duration.ofDays(3));
        watcher.sweep();

        assertThat(jdbc.queryForObject("select status from shard_vn.booking where booking_id = ?", String.class,
                booking.bookingId())).isEqualTo("PENDING_APPROVAL");
        assertThat(nights(room, "reserved_quantity")).containsExactly(1, 1);
    }

    @Test
    void anExpiredOrReplacedQuoteReservesNothing() {
        UUID room = room(5);
        QuoteHolds.Held expired = quote("cust-3", room, 2, 1, 0, null);
        CLOCK.advance(Duration.ofMinutes(15));

        assertFails(() -> bookings.createBooking(bookingFor(expired, "cust-3", r -> r)),
                BookingErrorCode.QUOTE_EXPIRED);

        QuoteHolds.Held replaced = quote("cust-4", room, 2, 1, 0, null);
        quote("cust-4", room, 2, 1, 0, null);                                 // same customer quotes again
        assertFails(() -> bookings.createBooking(bookingFor(replaced, "cust-4", r -> r)),
                BookingErrorCode.QUOTE_EXPIRED);

        assertThat(nights(room, "reserved_quantity")).containsOnly(0);
        assertThat(bookingCount(room)).isZero();
    }

    @Test
    void aBookingThatDoesNotMatchItsQuoteReservesNothing() {
        UUID room = room(5);
        QuoteHolds.Held quote = quote("cust-5", room, 2, 2, 0, null);

        assertFails(() -> bookings.createBooking(bookingFor(quote, "someone-else", r -> r)),
                BookingErrorCode.QUOTE_MISMATCH);
        assertFails(() -> bookings.createBooking(bookingFor(quote, "cust-5",
                r -> with(r, r.checkInDate().plusDays(1), r.quantity(), r.adults(), r.payment()))),
                BookingErrorCode.QUOTE_MISMATCH);
        assertFails(() -> bookings.createBooking(bookingFor(quote, "cust-5",
                r -> with(r, r.checkInDate(), 1, 2, r.payment()))),                  // 1 room, not 2
                BookingErrorCode.QUOTE_MISMATCH);
        assertFails(() -> bookings.createBooking(bookingFor(UUID.randomUUID(), quote, "cust-5", r -> r)),
                BookingErrorCode.QUOTE_MISMATCH);                              // no such quote

        assertThat(quoteStatus(quote.quoteId())).isEqualTo("ACTIVE");      // the hold is untouched
        assertThat(nights(room, "held_quantity")).containsExactly(2, 2);
        assertThat(nights(room, "reserved_quantity")).containsOnly(0);
    }

    @Test
    void moreRoomsThanGuestsOrMoreGuestsThanBedsIsRejectedWithoutReserving() {
        UUID room = room(5);                                                   // max 2 guests per room
        QuoteHolds.Held quote = quote("cust-6", room, 2, 2, 0, null);

        assertFails(() -> bookings.createBooking(bookingFor(quote, "cust-6",
                r -> with(r, r.checkInDate(), 3, 2, r.payment()))),
                BookingErrorCode.BOOKING_QUANTITY_EXCEEDS_GUESTS);              // 3 rooms, 2 guests
        assertFails(() -> bookings.createBooking(bookingFor(quote, "cust-6",
                r -> with(r, r.checkInDate(), 2, 5, r.payment()))),
                BookingErrorCode.OCCUPANCY_EXCEEDED);                           // 5 guests in 2 double rooms

        assertThat(quoteStatus(quote.quoteId())).isEqualTo("ACTIVE");
        assertThat(nights(room, "reserved_quantity")).containsOnly(0);
    }

    @Test
    void thePaymentMustBeTheQuoteTotal() {
        UUID room = room(5);
        QuoteHolds.Held quote = quote("cust-7", room, 2, 1, 0, null);
        BookingCommands.Payment p = escrow(quote);
        BookingCommands.Payment short1 = new BookingCommands.Payment(p.mode(), p.gateway(), p.orderId(),
                p.paymentReference(), p.chargeReference(), p.state(),
                Money.usd(quote.total().amountMinor() - 1), p.paidAt());

        assertFails(() -> bookings.createBooking(bookingFor(quote, "cust-7",
                r -> with(r, r.checkInDate(), r.quantity(), r.adults(), short1))),
                BookingErrorCode.PAYMENT_AMOUNT_MISMATCH);
        assertThat(nights(room, "reserved_quantity")).containsOnly(0);
    }

    @Test
    void aDirectPayPalPaymentIsRefusedWithoutReserving() {
        UUID room = room(5);
        QuoteHolds.Held quote = quote("cust-direct", room, 2, 1, 0, null);
        BookingCommands.Payment paypal = new BookingCommands.Payment(PaymentMode.DIRECT,
                PaymentGateway.PAYPAL_SANDBOX, "order-" + quote.quoteId(), "PAYID-" + quote.quoteId(), null,
                PaymentState.CAPTURED, quote.total(), Instant.parse("2027-04-01T03:02:10Z"));

        assertFails(() -> bookings.createBooking(bookingFor(quote, "cust-direct",
                r -> with(r, r.checkInDate(), r.quantity(), r.adults(), paypal))),
                CommonErrorCode.BUSINESS_RULE_VIOLATION);
        assertThat(nights(room, "reserved_quantity")).containsOnly(0);
        assertThat(bookingCount(room)).isZero();
    }

    @Test
    void aResendReturnsTheSameBookingEvenAfterTheHoldWouldHaveExpired() {
        UUID room = room(5);
        QuoteHolds.Held quote = quote("cust-8", room, 2, 1, 0, null);
        BookingCommands.Create request = bookingFor(quote, "cust-8", r -> r);
        BookingCommands.Created first = bookings.createBooking(request);

        CLOCK.advance(Duration.ofHours(1));                                    // reply lost, CP resends later
        BookingCommands.Created again = bookings.createBooking(request);

        assertThat(again.replayed()).isTrue();
        assertThat(again.bookingId()).isEqualTo(first.bookingId());
        assertThat(again.bookingCode()).isEqualTo(first.bookingCode());
        assertThat(bookingCount(room)).isEqualTo(1);
        assertThat(nights(room, "reserved_quantity")).containsExactly(1, 1);
    }

    @Test
    void aUsedQuoteOrderOrPaymentCannotPayForAnotherBooking() {
        UUID room = room(5);
        QuoteHolds.Held first = quote("cust-9", room, 2, 1, 0, null);
        BookingCommands.Create paid = bookingFor(first, "cust-9", r -> r);
        bookings.createBooking(paid);

        // the same quote with a different order
        BookingCommands.Payment p = paid.payment();
        BookingCommands.Payment otherOrder = new BookingCommands.Payment(p.mode(), p.gateway(), "order-other",
                "pi_other", "ch_other", p.state(), p.amount(), p.paidAt());
        assertFails(() -> bookings.createBooking(with(paid, paid.checkInDate(), paid.quantity(), paid.adults(),
                otherOrder)), BookingErrorCode.QUOTE_ALREADY_CONSUMED);

        // another quote paid with the first booking's order, or its Stripe payment
        QuoteHolds.Held second = quote("cust-10", room, 2, 1, 0, null);
        BookingCommands.Payment sameOrder = new BookingCommands.Payment(p.mode(), p.gateway(), p.orderId(),
                "pi_new", "ch_new", p.state(), second.total(), p.paidAt());
        assertFails(() -> bookings.createBooking(bookingFor(second, "cust-10",
                r -> with(r, r.checkInDate(), r.quantity(), r.adults(), sameOrder))),
                BookingErrorCode.ORDER_ALREADY_BOUND);
        BookingCommands.Payment samePayment = new BookingCommands.Payment(p.mode(), p.gateway(), "order-new",
                p.paymentReference(), "ch_new", p.state(), second.total(), p.paidAt());
        assertFails(() -> bookings.createBooking(bookingFor(second, "cust-10",
                r -> with(r, r.checkInDate(), r.quantity(), r.adults(), samePayment))),
                BookingErrorCode.PAYMENT_ALREADY_BOUND);

        assertThat(quoteStatus(second.quoteId())).isEqualTo("ACTIVE");
        assertThat(bookingCount(room)).isEqualTo(1);
    }

    @Test
    void badInputIsAValidationError() {
        UUID room = room(5);
        QuoteHolds.Held quote = quote("cust-11", room, 2, 1, 0, null);
        BookingCommands.Payment p = escrow(quote);
        BookingCommands.Payment noCharge = new BookingCommands.Payment(p.mode(), p.gateway(), p.orderId(),
                p.paymentReference(), null, p.state(), p.amount(), p.paidAt());   // ESCROW needs a charge

        assertFails(() -> bookings.createBooking(bookingFor(quote, "cust-11",
                r -> with(r, r.checkInDate(), r.quantity(), r.adults(), noCharge))),
                CommonErrorCode.VALIDATION_ERROR);
        assertFails(() -> bookings.createBooking(new BookingCommands.Create("CP", quote.quoteId(),
                new BookingCommands.Customer("cust-11", "not-an-email", "0901", "Vietnam"),
                standard(), room, APR_10, APR_10.plusDays(2), 1, 1, 0, p, "x".repeat(501))),
                CommonErrorCode.VALIDATION_ERROR);
    }

    // ---------------------------------------------------------------------------------------------------------

    private UUID room(int totalQuantity) {
        CatalogueEvents.Branch branch = new CatalogueEvents.Branch(UUID.randomUUID(), UUID.randomUUID(),
                "Riverside Homestay", "1 Main Street", "Hoi An", "VN", "Asia/Ho_Chi_Minh", "+842353861234",
                LocalTime.of(14, 0), LocalTime.of(12, 0));
        CatalogueEvents.Room room = new CatalogueEvents.Room(UUID.randomUUID(), branch.branchId(), "VN",
                "Deluxe Double", 2, totalQuantity, Money.usd(2500));
        replicas.applyBranch(branch);
        replicas.applyRoom(room, false);
        return room.roomId();
    }

    private QuoteHolds.Held quote(String customerId, UUID roomId, int nights, int quantity, int children,
                                  QuoteHolds.Discount discount) {
        int adults = Math.max(1, quantity + 1 - children);
        return holds.placeHold(new QuoteHolds.Place(QuoteHoldService.quoteIdFor("CP", UUID.randomUUID()), "CP",
                customerId, roomId, APR_10, APR_10.plusDays(nights), quantity, adults, children, PaymentMode.ESCROW,
                discount == null ? standard() : premiumMembership(), Money.usd(2500), discount, "acct_test"));
    }

    private static QuoteHolds.Discount premium() {
        return new QuoteHolds.Discount(UUID.randomUUID(), "Premium 15% Off", DiscountType.PERCENTAGE, 15,
                Money.usd(2250));
    }

    private static QuoteHolds.Membership standard() {
        return new QuoteHolds.Membership(MembershipTier.STANDARD, MembershipStatus.NONE, null);
    }

    private static QuoteHolds.Membership premiumMembership() {
        return new QuoteHolds.Membership(MembershipTier.PREMIUM, MembershipStatus.ACTIVE,
                Instant.parse("2027-08-01T00:00:00Z"));
    }

    private static BookingCommands.Payment escrow(QuoteHolds.Held quote) {
        return new BookingCommands.Payment(PaymentMode.ESCROW, PaymentGateway.STRIPE_SANDBOX,
                "order-" + quote.quoteId(), "pi_" + quote.quoteId(), "ch_" + quote.quoteId(),
                PaymentState.CAPTURED_HELD, quote.total(), Instant.parse("2027-04-01T03:02:10Z"));
    }

    /** The booking request that exactly matches the quote, then changed by {@code change}. */
    private static BookingCommands.Create bookingFor(QuoteHolds.Held quote, String customerId,
                                                     UnaryOperator<BookingCommands.Create> change) {
        return bookingFor(quote.quoteId(), quote, customerId, change);
    }

    private static BookingCommands.Create bookingFor(UUID quoteId, QuoteHolds.Held quote, String customerId,
                                                     UnaryOperator<BookingCommands.Create> change) {
        QuoteHolds.Membership membership = quote.discount() == null ? standard() : premiumMembership();
        return change.apply(new BookingCommands.Create("CP", quoteId,
                new BookingCommands.Customer(customerId, "tim@example.com", "+84901234567", "VN"), membership,
                quote.roomId(), quote.checkInDate(), quote.checkOutDate(), quote.quantity(), quote.adults(),
                quote.children(), escrow(quote), "Late arrival"));
    }

    private static BookingCommands.Create with(BookingCommands.Create r, LocalDate checkIn, int quantity, int adults,
                                               BookingCommands.Payment payment) {
        return new BookingCommands.Create(r.sourcePlatform(), r.quoteId(), r.customer(), r.membership(), r.roomId(),
                checkIn, checkIn.plusDays(r.checkOutDate().toEpochDay() - r.checkInDate().toEpochDay()), quantity,
                adults, r.children(), payment, r.specialRequest());
    }

    private static void assertFails(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(expected));
    }

    private String quoteStatus(UUID quoteId) {
        return jdbc.queryForObject("select status from shard_vn.quote where quote_id = ?", String.class, quoteId);
    }

    private List<Integer> nights(UUID roomId, String column) {
        return jdbc.queryForList("select " + column + " from shard_vn.room_night_inventory where room_id = ? "
                + "order by stay_date", Integer.class, roomId);
    }

    private int bookingCount(UUID roomId) {
        return jdbc.queryForObject("""
                select count(*) from shard_vn.booking b join shard_vn.quote q on q.quote_id = b.quote_id
                where q.room_id = ?""", Integer.class, roomId);
    }
}
