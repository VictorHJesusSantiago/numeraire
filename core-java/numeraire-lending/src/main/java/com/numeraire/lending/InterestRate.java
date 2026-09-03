package com.numeraire.lending;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * An interest rate, with the period it applies to and whether it compounds.
 *
 * <p>A rate is meaningless without both. "Twelve percent" is a different amount of money depending
 * on whether it is a year or a month, and on whether monthly interest is charged on the original
 * balance or on the balance including interest already added. Brazilian consumer lending quotes
 * monthly and compounds; the same loan quoted annually at a nominal rate is a different contract.
 *
 * <p>The conversion between periods is the part that goes wrong. An annual effective rate of 12
 * percent is <b>not</b> 1 percent a month: it is the twelfth root of 1.12, which is 0.9489 percent.
 * Dividing by twelve gives a monthly rate that compounds back up to 12.68 percent a year, and that
 * 0.68 is the difference between the rate on the contract and the rate the customer pays. It is
 * exactly the arithmetic the CET disclosure exists to expose.
 */
public record InterestRate(BigDecimal rate, Period period, boolean compounds) {

    /** Enough places that the twelfth root of a rate does not lose money over a long schedule. */
    private static final MathContext PRECISION = new MathContext(24, RoundingMode.HALF_EVEN);

    public enum Period {

        DAILY(365),
        MONTHLY(12),
        YEARLY(1);

        private final int perYear;

        Period(int perYear) {
            this.perYear = perYear;
        }

        public int perYear() {
            return perYear;
        }
    }

    public InterestRate {
        Objects.requireNonNull(rate, "rate");
        Objects.requireNonNull(period, "period");
        if (rate.signum() < 0) {
            throw new IllegalArgumentException("a negative interest rate: " + rate);
        }
    }

    /** A rate given as a percentage: {@code percent("1.99", MONTHLY)} is 1.99 percent a month. */
    public static InterestRate percent(String percentage, Period period) {
        return new InterestRate(
                new BigDecimal(percentage).divide(BigDecimal.valueOf(100), PRECISION),
                period, true);
    }

    /** A rate given as a fraction: 0.0199 is 1.99 percent. */
    public static InterestRate fraction(BigDecimal fraction, Period period) {
        return new InterestRate(fraction, period, true);
    }

    /**
     * A nominal rate, which does not compound within its own period.
     *
     * <p>Twelve percent a year nominal, charged monthly, means one percent a month -- and that
     * compounds to 12.68 percent over the year. The quoted number and the paid number differ, which
     * is legal, disclosed, and the reason the effective rate has to be computed rather than read off
     * the contract.
     */
    public static InterestRate nominal(String percentage, Period period) {
        return new InterestRate(
                new BigDecimal(percentage).divide(BigDecimal.valueOf(100), PRECISION),
                period, false);
    }

    public BigDecimal asPercentage() {
        return rate.multiply(BigDecimal.valueOf(100)).setScale(6, RoundingMode.HALF_EVEN);
    }

    /** One plus the rate: the factor a balance is multiplied by over one period. */
    public BigDecimal growthFactor() {
        return BigDecimal.ONE.add(rate);
    }

    /**
     * The same rate expressed over a different period.
     *
     * <p>Compounding converts by taking a root or a power; a nominal rate converts by simple
     * proportion. The two give different answers and the difference is not small over a year.
     */
    public InterestRate per(Period target) {
        if (target == period) {
            return this;
        }
        if (!compounds) {
            // A nominal rate converts by simple proportion, and what comes out is the rate that is
            // actually applied each period -- which does compound from there. Twelve percent a year
            // nominal is one percent a month, and that one percent is effective, not nominal: it is
            // charged on a balance that already includes last month's interest. Carrying the
            // nominal flag through the conversion is what made a later per(YEARLY) divide back to
            // twelve instead of compounding up to 12.6825.
            BigDecimal converted = rate
                    .multiply(BigDecimal.valueOf(period.perYear()), PRECISION)
                    .divide(BigDecimal.valueOf(target.perYear()), PRECISION);
            return new InterestRate(converted, target, true);
        }

        // (1 + i)^(n_from / n_to) - 1, done as a power when the exponent is a whole number and as a
        // root otherwise, because BigDecimal has neither operation and both have to be built.
        int from = period.perYear();
        int to = target.perYear();
        BigDecimal factor = growthFactor();

        if (from % to == 0) {
            return new InterestRate(factor.pow(from / to, PRECISION).subtract(BigDecimal.ONE),
                    target, true);
        }
        if (to % from == 0) {
            return new InterestRate(nthRoot(factor, to / from).subtract(BigDecimal.ONE),
                    target, true);
        }
        BigDecimal yearly = factor.pow(from, PRECISION);
        return new InterestRate(nthRoot(yearly, to).subtract(BigDecimal.ONE), target, true);
    }

    /**
     * The nth root by Newton's method, since BigDecimal has no such operation.
     *
     * <p>Written out rather than routed through {@code Math.pow} on a double, because a schedule of
     * four hundred and twenty instalments multiplies the rate by itself four hundred and twenty
     * times, and a double's error at the fifteenth place compounds into centavos.
     */
    static BigDecimal nthRoot(BigDecimal value, int n) {
        if (value.signum() <= 0) {
            throw new IllegalArgumentException("the root of a non-positive number: " + value);
        }
        BigDecimal guess = BigDecimal.valueOf(Math.pow(value.doubleValue(), 1.0 / n));
        BigDecimal degree = BigDecimal.valueOf(n);

        for (int iteration = 0; iteration < 60; iteration++) {
            BigDecimal power = guess.pow(n - 1, PRECISION);
            BigDecimal next = guess
                    .multiply(degree.subtract(BigDecimal.ONE), PRECISION)
                    .add(value.divide(power, PRECISION), PRECISION)
                    .divide(degree, PRECISION);
            if (next.subtract(guess).abs().compareTo(new BigDecimal("1E-22")) < 0) {
                return next;
            }
            guess = next;
        }
        return guess;
    }

    /**
     * The effective annual rate, which is the number that can be compared across contracts.
     *
     * <p>Defined only for a compounding rate. A nominal rate has no effective equivalent until
     * someone says how often it is actually charged: 12 percent a year nominal is 12.6825 percent
     * effective if it compounds monthly, 12.5509 if quarterly, and exactly 12 if it is charged once
     * at the end. The rate alone does not carry that, so this refuses rather than picking a
     * frequency and being quietly wrong.
     *
     * <p>The way to get there from a nominal rate is to state the frequency:
     * {@code nominal.per(MONTHLY).per(YEARLY)} converts to the period it is charged in and then
     * compounds that up.
     */
    public InterestRate effectiveAnnual() {
        if (!compounds) {
            throw new IllegalStateException(
                    "a nominal rate has no effective equivalent until the compounding frequency is"
                            + " stated; convert through the period it is charged in, as in"
                            + " per(MONTHLY).per(YEARLY)");
        }
        return per(Period.YEARLY);
    }

    @Override
    public String toString() {
        return asPercentage().stripTrailingZeros().toPlainString() + "% "
                + (period == Period.MONTHLY ? "a.m." : period == Period.YEARLY ? "a.a." : "a.d.")
                + (compounds ? "" : " nominal");
    }
}
