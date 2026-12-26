package com.roomscanner.pp.booking.application.dto;

import com.roomscanner.pp.common.money.Money;
import com.roomscanner.pp.common.types.DiscountType;
import com.roomscanner.pp.common.types.MembershipStatus;
import com.roomscanner.pp.common.types.MembershipTier;
import com.roomscanner.pp.common.types.PaymentMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Input and output of {@code QuoteHoldService}: placing a quote's hold and the stored quote it returns. */
public final class QuoteHolds {

    private QuoteHolds() {
    }

    /**
     * Place the hold for a quote (PP-OP-05). The caller (#273) has already checked the request and calculated the
     * price (#214); this stores both and holds the rooms.
     *
     * @param quoteId          stable for one request: use {@code QuoteHoldService.quoteIdFor(source, idempotencyKey)},
     *                         so a resend finds the quote it already placed
     * @param sourcePlatform   who asked, e.g. {@code CP}; one active hold per source, customer and room
     * @param discount         the applied Premium discount, or {@code null}
     * @param payeeAccountId   the provider's payment account for the reply, or {@code null}
     */
    @SuppressWarnings("java:S107") // mirrors the contract's quote fields
    public record Place(UUID quoteId, String sourcePlatform, String customerId, UUID roomId, LocalDate checkInDate,
                        LocalDate checkOutDate, int quantity, int adults, int children, PaymentMode paymentMode,
                        Membership membership, Money unitPricePerNight, Discount discount,
                        String payeeAccountId) {
    }

    /** The membership snapshot the request carried ({@code MembershipSnapshot}). */
    public record Membership(MembershipTier tier, MembershipStatus status, Instant validUntil) {
    }

    /** A Premium discount applied to the quote ({@code AppliedDiscount}); {@code amount} is the money taken off. */
    public record Discount(UUID discountPackageId, String name, DiscountType type, int value, Money amount) {
    }

    /**
     * The stored quote and its hold. {@code total = subtotal - discount.amount}, the amount the customer pays.
     *
     * @param replayed {@code true} when the quote already existed: the original is returned unchanged, including
     *                 its {@code holdExpiresAt}, and no hold was placed or extended
     */
    @SuppressWarnings("java:S107") // mirrors the contract's quote reply
    public record Held(UUID quoteId, UUID roomId, UUID branchId, UUID providerId, String country,
                       LocalDate checkInDate, LocalDate checkOutDate, int quantity, int adults, int children,
                       PaymentMode paymentMode, int nights, Money unitPricePerNight, Money subtotal,
                       Discount discount, Money total, String payeeAccountId, Instant holdExpiresAt,
                       Instant createdAt, boolean replayed) {
    }
}
