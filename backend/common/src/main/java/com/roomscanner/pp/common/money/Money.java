package com.roomscanner.pp.common.money;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An amount in minor units (cents) and an ISO-4217 currency (api-contract {@code 02-shared-types.md}).
 * Never use {@code double} for money.
 *
 * <pre>{@code { "amountMinor": 9000, "currency": "USD" }  // USD 90.00 }</pre>
 */
public record Money(long amountMinor, String currency) {

    /** The squad uses USD everywhere. */
    public static final String USD = "USD";

    private static final Pattern CURRENCY = Pattern.compile("[A-Z]{3}");

    public Money {
        Objects.requireNonNull(currency, "currency");
        if (!CURRENCY.matcher(currency).matches()) {
            throw new IllegalArgumentException("currency must be an ISO-4217 code, got " + currency);
        }
        if (amountMinor < 0) {
            throw new IllegalArgumentException("amountMinor must be >= 0, got " + amountMinor);
        }
    }

    public static Money usd(long amountMinor) {
        return new Money(amountMinor, USD);
    }

    public static Money zero(String currency) {
        return new Money(0, currency);
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(amountMinor, other.amountMinor), currency);
    }

    /** @throws IllegalArgumentException if the result would be negative */
    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(amountMinor, other.amountMinor), currency);
    }

    public Money times(long factor) {
        if (factor < 0) {
            throw new IllegalArgumentException("factor must be >= 0, got " + factor);
        }
        return new Money(Math.multiplyExact(amountMinor, factor), currency);
    }

    @JsonIgnore
    public boolean isZero() {
        return amountMinor == 0;
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("Currency mismatch: " + currency + " vs " + other.currency);
        }
    }
}
