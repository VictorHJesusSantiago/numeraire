package com.numeraire.fx;

import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * A forward rate: the price of a currency for delivery later.
 *
 * <p>The forward is <b>not a forecast</b>. It is arbitrage: if a dollar bought today can be
 * deposited at the US rate and a real at the Brazilian rate, then the rate for delivery in a year
 * is fixed by the difference between those two rates, and any other price lets someone borrow in
 * one currency, lend in the other and lock in a profit. That relationship is covered interest
 * parity, and it holds tightly enough that a trader quoting a forward is quoting an interest rate
 * differential rather than a view on the exchange rate.
 *
 * <p>Which is why the currency with the higher interest rate trades at a <b>discount</b> forward,
 * not a premium. The real yields more than the dollar, so a dollar bought for delivery in a year
 * costs more reais than one bought today -- and a treasury that reads that as the market
 * predicting a weaker real has misread a mechanical consequence of the rate difference as a
 * forecast. It happens constantly.
 *
 * <p>Forward points are quoted rather than outright rates because the points move much less than
 * the spot: a spot rate that jumps two percent leaves the points almost unchanged, since the
 * interest rates behind them have not moved. Quoting points separates what changed from what did
 * not.
 */
public record ForwardPoints(
        CurrencyPair pair,
        BigDecimal spot,
        BigDecimal baseRate,
        BigDecimal quoteRate,
        LocalDate spotDate,
        LocalDate valueDate) {

    private static final MathContext PRECISION = new MathContext(20, RoundingMode.HALF_EVEN);

    public ForwardPoints {
        Objects.requireNonNull(pair, "pair");
        Objects.requireNonNull(spot, "spot");
        Objects.requireNonNull(baseRate, "baseRate");
        Objects.requireNonNull(quoteRate, "quoteRate");
        Objects.requireNonNull(spotDate, "spotDate");
        Objects.requireNonNull(valueDate, "valueDate");

        if (spot.signum() <= 0) {
            throw new IllegalArgumentException("a spot rate is positive: " + spot);
        }
        if (valueDate.isBefore(spotDate)) {
            throw new IllegalArgumentException(
                    "a forward settles after spot, not before: " + valueDate + " before " + spotDate);
        }
    }

    /**
     * A forward priced from the two interest rates.
     *
     * @param baseRate the annual rate on the base currency
     * @param quoteRate the annual rate on the quote currency
     */
    public static ForwardPoints of(
            CurrencyPair pair, BigDecimal spot, BigDecimal baseRate, BigDecimal quoteRate,
            LocalDate spotDate, LocalDate valueDate) {
        return new ForwardPoints(pair, spot, baseRate, quoteRate, spotDate, valueDate);
    }

    /** The days from spot to value date. */
    public long days() {
        return ChronoUnit.DAYS.between(spotDate, valueDate);
    }

    /** The fraction of a year, on the money-market convention. */
    public BigDecimal yearFraction() {
        return BigDecimal.valueOf(days())
                .divide(BigDecimal.valueOf(360), PRECISION);
    }

    /**
     * The outright forward rate: {@code spot * (1 + quoteRate * t) / (1 + baseRate * t)}.
     *
     * <p>Covered interest parity. Any other price lets someone borrow in one currency, lend in the
     * other and lock in a profit.
     */
    public BigDecimal outright() {
        BigDecimal time = yearFraction();
        BigDecimal quoteLeg = BigDecimal.ONE.add(quoteRate.multiply(time, PRECISION));
        BigDecimal baseLeg = BigDecimal.ONE.add(baseRate.multiply(time, PRECISION));
        return spot.multiply(quoteLeg, PRECISION).divide(baseLeg, PRECISION);
    }

    /**
     * The forward points: the difference from spot, in the quote currency's smallest quoted unit.
     *
     * <p>Positive when the base currency trades at a premium, negative at a discount. The points
     * move much less than the spot, which is why they are quoted rather than the outright rate.
     */
    public BigDecimal points() {
        return outright().subtract(spot);
    }

    /**
     * Whether the base currency is more expensive forward than spot.
     *
     * <p>It is at a premium when the base currency's interest rate is the <b>lower</b> of the two.
     * Reading a premium as a market forecast of appreciation is the misreading this class exists to
     * prevent.
     */
    public boolean baseAtPremium() {
        return points().signum() > 0;
    }

    public boolean baseAtDiscount() {
        return points().signum() < 0;
    }

    /**
     * The annualised cost of hedging: the points as a rate.
     *
     * <p>This is the number a treasurer compares against the cost of not hedging, and it is
     * approximately the interest rate differential -- which is the whole point of covered interest
     * parity.
     */
    public BigDecimal annualisedCost() {
        if (days() == 0) {
            return BigDecimal.ZERO;
        }
        return points()
                .divide(spot, PRECISION)
                .divide(yearFraction(), PRECISION);
    }

    /** Converts an amount at the forward rate. */
    public Money convert(Money amount, RoundingMode rounding) {
        if (amount.currency().equals(pair.base())) {
            return Money.of(amount.toDecimal().multiply(outright(), PRECISION),
                    pair.quote(), rounding);
        }
        if (amount.currency().equals(pair.quote())) {
            return Money.of(
                    amount.toDecimal().divide(outright(), PRECISION), pair.base(), rounding);
        }
        throw new IllegalArgumentException(amount.currency().code() + " is not part of " + pair);
    }

    @Override
    public String toString() {
        return pair + " " + days() + "d forward " + outright().setScale(6, RoundingMode.HALF_EVEN)
                + " (" + (baseAtPremium() ? "+" : "") + points().setScale(6, RoundingMode.HALF_EVEN)
                + ")";
    }
}
