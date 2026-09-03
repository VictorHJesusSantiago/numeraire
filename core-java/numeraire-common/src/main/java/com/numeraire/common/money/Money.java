package com.numeraire.common.money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * An exact amount of one currency, held as a whole number of minor units.
 *
 * <p>Minor units rather than a decimal, because a balance is a count of the smallest thing the
 * currency has -- centavos, cents, yen -- and counting is exact where measuring is not. The
 * familiar objection to {@code double} is that 0.1 has no binary representation, but the practical
 * failure is subtler than a visibly wrong total: errors of 10^-16 accumulate silently across
 * millions of postings and a reconciliation that should be exactly zero comes out at 4.3e-9, which
 * no one can explain and no one can sign off.
 *
 * <p>{@link BigDecimal} would also be exact, and is rejected for a different reason: it carries a
 * scale that arithmetic can change, so 10.00 and 10.0 are two objects that are not {@code equals}
 * while being the same amount of money. A long is one representation of one amount.
 *
 * <p>Every operation that could lose information either refuses or takes an explicit rounding mode.
 * There is no silent rounding anywhere in this class.
 */
public final class Money implements Comparable<Money> {

    private final long minorUnits;
    private final CurrencyUnit currency;

    private Money(long minorUnits, CurrencyUnit currency) {
        this.minorUnits = minorUnits;
        this.currency = currency;
    }

    // ------------------------------------------------------------------ construction

    /** The amount holding exactly this many minor units -- centavos, cents, yen. */
    public static Money ofMinor(long minorUnits, CurrencyUnit currency) {
        Objects.requireNonNull(currency, "currency");
        return new Money(minorUnits, currency);
    }

    public static Money ofMinor(long minorUnits, String currencyCode) {
        return ofMinor(minorUnits, Currencies.of(currencyCode));
    }

    /** A whole number of major units: five reais rather than five hundred centavos. */
    public static Money major(long majorUnits, CurrencyUnit currency) {
        Objects.requireNonNull(currency, "currency");
        return new Money(Math.multiplyExact(majorUnits, currency.minorUnitsPerMajor()), currency);
    }

    public static Money major(long majorUnits, String currencyCode) {
        return major(majorUnits, Currencies.of(currencyCode));
    }

    /**
     * A decimal amount, which must land exactly on a minor unit.
     *
     * <p>It refuses rather than rounds. A caller passing 10.005 in a two-digit currency has either
     * made an arithmetic mistake or is holding a rate rather than an amount, and both are worth an
     * exception; a caller who genuinely wants rounding says so through the overload that takes a
     * rounding mode.
     */
    public static Money of(BigDecimal amount, CurrencyUnit currency) {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        BigDecimal scaled;
        try {
            scaled = amount.setScale(currency.minorUnitDigits(), RoundingMode.UNNECESSARY);
        } catch (ArithmeticException rounding) {
            throw new IllegalArgumentException(
                    amount.toPlainString() + " is not a whole number of " + currency.code()
                            + " minor units; pass a rounding mode to round it deliberately");
        }
        return new Money(scaled.movePointRight(currency.minorUnitDigits()).longValueExact(), currency);
    }

    public static Money of(String amount, CurrencyUnit currency) {
        return of(new BigDecimal(amount), currency);
    }

    public static Money of(String amount, String currencyCode) {
        return of(new BigDecimal(amount), Currencies.of(currencyCode));
    }

    /** A decimal amount rounded to the minor unit the stated way. */
    public static Money of(BigDecimal amount, CurrencyUnit currency, RoundingMode rounding) {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(rounding, "rounding");
        return new Money(
                amount.setScale(currency.minorUnitDigits(), rounding)
                        .movePointRight(currency.minorUnitDigits())
                        .longValueExact(),
                currency);
    }

    public static Money zero(CurrencyUnit currency) {
        return new Money(0L, currency);
    }

    public static Money zero(String currencyCode) {
        return zero(Currencies.of(currencyCode));
    }

    // ------------------------------------------------------------------ inspection

    public long minorUnits() {
        return minorUnits;
    }

    public CurrencyUnit currency() {
        return currency;
    }

    /** The amount as a decimal, scaled to the currency's minor unit. For display and for reports. */
    public BigDecimal toDecimal() {
        return BigDecimal.valueOf(minorUnits, currency.minorUnitDigits());
    }

    public boolean isZero() {
        return minorUnits == 0L;
    }

    public boolean isPositive() {
        return minorUnits > 0L;
    }

    public boolean isNegative() {
        return minorUnits < 0L;
    }

    public boolean isPositiveOrZero() {
        return minorUnits >= 0L;
    }

    public boolean isNegativeOrZero() {
        return minorUnits <= 0L;
    }

    public int signum() {
        return Long.signum(minorUnits);
    }

    // ------------------------------------------------------------------ arithmetic

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(minorUnits, other.minorUnits), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(minorUnits, other.minorUnits), currency);
    }

    public Money negated() {
        return new Money(Math.negateExact(minorUnits), currency);
    }

    public Money abs() {
        return minorUnits < 0 ? negated() : this;
    }

    /** Multiplication by a whole number is exact and needs no rounding decision. */
    public Money times(long factor) {
        return new Money(Math.multiplyExact(minorUnits, factor), currency);
    }

    /**
     * Multiplication by a rate -- an interest rate, a tax, an fx rate -- which always needs a
     * rounding mode, because the product almost never lands on a minor unit.
     */
    public Money times(BigDecimal factor, RoundingMode rounding) {
        Objects.requireNonNull(factor, "factor");
        Objects.requireNonNull(rounding, "rounding");
        return new Money(
                BigDecimal.valueOf(minorUnits).multiply(factor).setScale(0, rounding).longValueExact(),
                currency);
    }

    public Money dividedBy(long divisor, RoundingMode rounding) {
        if (divisor == 0) {
            throw new ArithmeticException("division of money by zero");
        }
        return new Money(
                BigDecimal.valueOf(minorUnits)
                        .divide(BigDecimal.valueOf(divisor), 0, rounding)
                        .longValueExact(),
                currency);
    }

    /** How many times the other amount fits into this one, as a rate rather than an amount. */
    public BigDecimal ratioTo(Money other, int scale) {
        requireSameCurrency(other);
        if (other.minorUnits == 0L) {
            throw new ArithmeticException("ratio to a zero amount");
        }
        return BigDecimal.valueOf(minorUnits)
                .divide(BigDecimal.valueOf(other.minorUnits), scale, RoundingMode.HALF_EVEN);
    }

    // ------------------------------------------------------------------ splitting

    /**
     * Splits the amount into that many parts whose total is exactly the original.
     *
     * <p>The naive version divides and hands back equal parts, and one centavo goes missing every
     * time the amount does not divide evenly: ten reais in three is 3.33 three times, which is
     * 9.99. That missing centavo is a real defect -- a suspense-account entry, a failed
     * reconciliation, and in an instalment plan a loan that never quite pays off. The remainder is
     * distributed here, one minor unit each, to the parts at the front.
     */
    public Money[] split(int parts) {
        if (parts <= 0) {
            throw new IllegalArgumentException("cannot split into " + parts + " parts");
        }
        long base = minorUnits / parts;
        long remainder = minorUnits - base * parts;
        long step = Long.signum(remainder);

        Money[] result = new Money[parts];
        long left = Math.abs(remainder);
        for (int i = 0; i < parts; i++) {
            long share = base;
            if (left > 0) {
                share += step;
                left--;
            }
            result[i] = new Money(share, currency);
        }
        return result;
    }

    /**
     * Splits the amount in the given proportions, exactly.
     *
     * <p>The remainder goes to the parts with the largest fractional entitlement, ties broken by
     * position -- the same largest-remainder rule used to apportion seats, and for the same reason:
     * it is the distribution that minimises how far any one party is from its true share.
     */
    public Money[] allocate(long... weights) {
        if (weights.length == 0) {
            throw new IllegalArgumentException("no weights to allocate by");
        }
        long total = 0L;
        for (long weight : weights) {
            if (weight < 0L) {
                throw new IllegalArgumentException("a negative allocation weight: " + weight);
            }
            total = Math.addExact(total, weight);
        }
        if (total == 0L) {
            throw new IllegalArgumentException("the allocation weights are all zero");
        }

        long[] share = new long[weights.length];
        long[] remainder = new long[weights.length];
        long distributed = 0L;
        for (int i = 0; i < weights.length; i++) {
            // The product can be large, so it goes through multiplyExact rather than wrapping.
            long numerator = Math.multiplyExact(minorUnits, weights[i]);
            share[i] = numerator / total;
            remainder[i] = Math.abs(numerator - share[i] * total);
            distributed = Math.addExact(distributed, share[i]);
        }

        long left = minorUnits - distributed;
        long step = Long.signum(left);
        Integer[] order = new Integer[weights.length];
        for (int i = 0; i < weights.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator
                .comparingLong((Integer i) -> remainder[i]).reversed()
                .thenComparingInt(i -> i));

        for (int i = 0; i < Math.abs(left); i++) {
            share[order[i % order.length]] += step;
        }

        Money[] result = new Money[weights.length];
        for (int i = 0; i < weights.length; i++) {
            result[i] = new Money(share[i], currency);
        }
        return result;
    }

    // ------------------------------------------------------------------ comparison

    public boolean isGreaterThan(Money other) {
        requireSameCurrency(other);
        return minorUnits > other.minorUnits;
    }

    public boolean isGreaterThanOrEqual(Money other) {
        requireSameCurrency(other);
        return minorUnits >= other.minorUnits;
    }

    public boolean isLessThan(Money other) {
        requireSameCurrency(other);
        return minorUnits < other.minorUnits;
    }

    public boolean isLessThanOrEqual(Money other) {
        requireSameCurrency(other);
        return minorUnits <= other.minorUnits;
    }

    public Money min(Money other) {
        return isLessThanOrEqual(other) ? this : other;
    }

    public Money max(Money other) {
        return isGreaterThanOrEqual(other) ? this : other;
    }

    /** Clamps into a range, both bounds inclusive. Used wherever a limit or a floor applies. */
    public Money clamp(Money lower, Money upper) {
        if (lower.isGreaterThan(upper)) {
            throw new IllegalArgumentException("an empty range: " + lower + " to " + upper);
        }
        return min(upper).max(lower);
    }

    public boolean hasSameCurrencyAs(Money other) {
        return currency.equals(other.currency);
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (!currency.equals(other.currency)) {
            throw new CurrencyMismatchException(currency, other.currency);
        }
    }

    // ------------------------------------------------------------------ aggregation

    /** Sums amounts that must all be in the given currency; the empty sum is zero, not an error. */
    public static Money sum(CurrencyUnit currency, Iterable<Money> amounts) {
        Objects.requireNonNull(currency, "currency");
        long total = 0L;
        for (Money amount : amounts) {
            if (!amount.currency.equals(currency)) {
                throw new CurrencyMismatchException(currency, amount.currency);
            }
            total = Math.addExact(total, amount.minorUnits);
        }
        return new Money(total, currency);
    }

    public static Money sum(CurrencyUnit currency, Money... amounts) {
        return sum(currency, Arrays.asList(amounts));
    }

    /** Sums a non-empty list, taking the currency from the first element. */
    public static Money sum(List<Money> amounts) {
        if (amounts.isEmpty()) {
            throw new IllegalArgumentException("an empty sum has no currency; pass one explicitly");
        }
        return sum(amounts.get(0).currency, amounts);
    }

    public static List<Money> listOf(Money... amounts) {
        return new ArrayList<>(Arrays.asList(amounts));
    }

    // ------------------------------------------------------------------ object

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return Long.compare(minorUnits, other.minorUnits);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Money money
                && money.minorUnits == minorUnits
                && money.currency.equals(currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(minorUnits, currency);
    }

    /** A plain decimal with a code, never a locale-formatted string. */
    @Override
    public String toString() {
        return toDecimal().toPlainString() + " " + currency.code();
    }
}
