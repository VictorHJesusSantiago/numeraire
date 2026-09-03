package com.numeraire.fx;

import com.numeraire.common.money.CurrencyUnit;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Builds a quote for a pair nobody quotes directly, out of two that are quoted.
 *
 * <p>There is no liquid market in Brazilian reais against Japanese yen. A bank asked for one prices
 * it through the dollar: BRL/USD and USD/JPY are both liquid, and the product of the two is the
 * cross. Almost every currency pair in the world is priced this way.
 *
 * <p><b>The spreads compound.</b> A cross built from two quotes each two basis points wide is
 * roughly four basis points wide, because the customer crosses both spreads -- selling reais for
 * dollars at one bad price and dollars for yen at another. Computing the cross from the two mid
 * rates and then applying a single spread understates the cost, and the difference comes out of the
 * bank on every trade.
 *
 * <p>So the sides are crossed independently: the cross bid is built from the two bids, the cross ask
 * from the two asks, and the arithmetic falls out of which way each pair points.
 */
public final class CrossRate {

    private static final MathContext PRECISION = new MathContext(20, RoundingMode.HALF_EVEN);

    private CrossRate() {
    }

    /**
     * The quote for base against quote, derived through the currency the two inputs share.
     *
     * @throws IllegalArgumentException if the two quotes share no currency, or if the requested
     *     pair is not what crossing them produces
     */
    public static FxQuote cross(FxQuote left, FxQuote right, CurrencyUnit base, CurrencyUnit quote) {
        CurrencyUnit bridge = left.pair().commonWith(right.pair()).orElseThrow(
                () -> new IllegalArgumentException(left.pair() + " and " + right.pair()
                        + " share no currency to cross through"));

        // Orient both quotes so the bridge is the quote currency of the first and the base of the
        // second: base/bridge then bridge/quote, which multiplies straight through.
        FxQuote first = left.pair().base().equals(base) ? left : left.inverted();
        FxQuote second = right.pair().base().equals(bridge) ? right : right.inverted();

        if (!first.pair().base().equals(base) || !first.pair().quote().equals(bridge)) {
            throw new IllegalArgumentException(
                    left.pair() + " cannot be oriented as " + base.code() + "/" + bridge.code());
        }
        if (!second.pair().quote().equals(quote)) {
            throw new IllegalArgumentException(
                    right.pair() + " cannot be oriented as " + bridge.code() + "/" + quote.code());
        }

        // Each side crosses with its own counterpart, so the customer pays both spreads.
        BigDecimal bid = first.bid().multiply(second.bid(), PRECISION);
        BigDecimal ask = first.ask().multiply(second.ask(), PRECISION);

        // The older of the two: a cross is only as fresh as its stalest leg, and reporting the
        // newer timestamp would make a stale rate look current.
        Instant takenAt = left.takenAt().isBefore(right.takenAt())
                ? left.takenAt()
                : right.takenAt();

        return new FxQuote(CurrencyPair.of(base, quote), bid, ask, takenAt);
    }

    /** The cross for the pair the two quotes naturally produce, without naming it. */
    public static FxQuote cross(FxQuote left, FxQuote right) {
        CurrencyUnit bridge = left.pair().commonWith(right.pair()).orElseThrow(
                () -> new IllegalArgumentException(left.pair() + " and " + right.pair()
                        + " share no currency to cross through"));
        return cross(left, right, left.pair().other(bridge), right.pair().other(bridge));
    }
}
