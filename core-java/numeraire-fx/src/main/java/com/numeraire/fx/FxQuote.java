package com.numeraire.fx;

import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;

/**
 * A two-sided quote: the price at which the market buys the base currency, and the price at which
 * it sells it.
 *
 * <p>One rate is not enough, and a system built on a single mid rate cannot be made correct later.
 * A bank buys dollars at 5.48 and sells them at 5.52, and the four centavos between are where the
 * business is. Storing 5.50 and applying a margin at the edge means every part of the system that
 * touches the rate has to remember to apply it, and the one that forgets gives the customer the
 * interbank price.
 *
 * <p>Bid and ask are always from the market maker's point of view, never the customer's. The bid is
 * what the maker pays for the base currency, so it is the worse price for a customer selling; the
 * ask is what the maker charges, so it is the worse price for a customer buying. Getting that
 * backwards inverts the spread and the bank pays the customer to trade.
 *
 * <p>Every quote carries the moment it was taken. An fx rate without a timestamp cannot be audited,
 * cannot be reconciled against the counterparty's version of the same trade, and cannot answer the
 * only question that matters after a dispute: what was the rate when the customer clicked.
 */
public record FxQuote(CurrencyPair pair, BigDecimal bid, BigDecimal ask, Instant takenAt) {

    private static final MathContext PRECISION = new MathContext(20, RoundingMode.HALF_EVEN);

    public FxQuote {
        Objects.requireNonNull(pair, "pair");
        Objects.requireNonNull(bid, "bid");
        Objects.requireNonNull(ask, "ask");
        Objects.requireNonNull(takenAt, "takenAt");

        if (bid.signum() <= 0 || ask.signum() <= 0) {
            throw new IllegalArgumentException("an exchange rate is positive: " + bid + "/" + ask);
        }
        if (bid.compareTo(ask) > 0) {
            // A crossed quote means the maker will buy higher than it sells, which is free money
            // for anyone who notices. It is always a data error, and letting it through means the
            // error is discovered by whoever notices first.
            throw new IllegalArgumentException("a crossed quote on " + pair
                    + ": the bid " + bid + " is above the ask " + ask);
        }
    }

    /** A two-sided quote. */
    public static FxQuote of(CurrencyPair pair, String bid, String ask, Instant takenAt) {
        return new FxQuote(pair, new BigDecimal(bid), new BigDecimal(ask), takenAt);
    }

    /**
     * A quote built from a mid rate and a spread expressed in basis points, split evenly.
     *
     * <p>Convenient and worth being explicit about: real spreads are not symmetric around the mid,
     * and a maker's skew is a position rather than a fee.
     */
    public static FxQuote fromMid(
            CurrencyPair pair, BigDecimal mid, int spreadBasisPoints, Instant takenAt) {
        BigDecimal half = mid
                .multiply(BigDecimal.valueOf(spreadBasisPoints), PRECISION)
                .divide(BigDecimal.valueOf(20_000), PRECISION);
        return new FxQuote(pair, mid.subtract(half), mid.add(half), takenAt);
    }

    /** The mid rate: the average of the two sides, and a price nobody actually trades at. */
    public BigDecimal mid() {
        return bid.add(ask).divide(BigDecimal.valueOf(2), PRECISION);
    }

    /** Ask minus bid, in the quote currency. */
    public BigDecimal spread() {
        return ask.subtract(bid);
    }

    /** The spread as a fraction of the mid, in basis points -- how quotes are actually compared. */
    public BigDecimal spreadBasisPoints() {
        return spread()
                .divide(mid(), PRECISION)
                .multiply(BigDecimal.valueOf(10_000))
                .setScale(4, RoundingMode.HALF_EVEN);
    }

    /**
     * The same quote seen from the other currency.
     *
     * <p>The sides swap as well as invert: the reciprocal of the ask becomes the bid, because the
     * price at which the maker sells dollars for reais is the price at which it buys reais for
     * dollars. Inverting both and leaving them in place produces a crossed quote, which is why the
     * constructor refuses one -- the check catches this exact mistake.
     */
    public FxQuote inverted() {
        return new FxQuote(
                pair.inverted(),
                BigDecimal.ONE.divide(ask, PRECISION),
                BigDecimal.ONE.divide(bid, PRECISION),
                takenAt);
    }

    // ------------------------------------------------------------------ conversion

    /**
     * Converts an amount, applying whichever side of the quote is against the customer.
     *
     * <p>Which side that is follows from the direction, not from a flag: a customer handing over the
     * base currency is selling it, so the maker pays its bid. There is no parameter for it because a
     * parameter would eventually be passed wrongly, and the resulting error is a silent transfer of
     * the whole spread to the wrong party.
     */
    public Money convert(Money amount, RoundingMode rounding) {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(rounding, "rounding");

        if (amount.currency().equals(pair.base())) {
            return applyRate(amount, bid, pair.quote(), rounding);
        }
        if (amount.currency().equals(pair.quote())) {
            return applyRate(amount, BigDecimal.ONE.divide(ask, PRECISION), pair.base(), rounding);
        }
        throw new IllegalArgumentException(
                amount.currency().code() + " is not part of " + pair);
    }

    /** Converts at the mid rate. For valuation and reporting, never for a customer trade. */
    public Money convertAtMid(Money amount, RoundingMode rounding) {
        if (amount.currency().equals(pair.base())) {
            return applyRate(amount, mid(), pair.quote(), rounding);
        }
        if (amount.currency().equals(pair.quote())) {
            return applyRate(amount, BigDecimal.ONE.divide(mid(), PRECISION), pair.base(), rounding);
        }
        throw new IllegalArgumentException(amount.currency().code() + " is not part of " + pair);
    }

    /**
     * Applies a rate across a currency boundary, respecting each currency's own minor unit.
     *
     * <p>The scaling is the part that is easy to get wrong. Converting 100 JPY to BRL is not
     * {@code 100 * rate} in minor units: the yen has no minor unit and the real has two, so the
     * factor between their minor units is a hundred. Multiplying the raw minor-unit counts produces
     * an answer that is out by a power of ten, and the direction of the error depends on which way
     * the conversion runs.
     */
    private static Money applyRate(
            Money amount, BigDecimal rate, CurrencyUnit target, RoundingMode rounding) {
        BigDecimal converted = amount.toDecimal().multiply(rate, PRECISION);
        return Money.of(converted, target, rounding);
    }

    /**
     * Whether the quote is still usable at the given moment.
     *
     * <p>Rates go stale in seconds in a liquid market. Honouring a quote from ten minutes ago is not
     * generosity, it is an option the customer holds against the bank for free -- they take it if
     * the market moved their way and walk away if it did not.
     */
    public boolean isFreshAt(Instant now, java.time.Duration life) {
        return !now.isAfter(takenAt.plus(life));
    }

    @Override
    public String toString() {
        return pair + " " + bid.toPlainString() + "/" + ask.toPlainString()
                + " at " + takenAt;
    }
}
