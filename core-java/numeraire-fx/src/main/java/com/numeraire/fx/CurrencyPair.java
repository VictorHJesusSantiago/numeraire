package com.numeraire.fx;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.CurrencyUnit;
import java.util.List;
import java.util.Objects;

/**
 * An ordered pair of currencies. USD/BRL is not BRL/USD, and the difference is a factor of thirty.
 *
 * <p>The first currency is the base and the second the quote: a rate of 5.50 on USD/BRL means one
 * dollar buys 5.50 reais. Writing the pair the other way round with the same number means one real
 * buys 5.50 dollars, which is wrong by a factor of thirty and looks entirely plausible in a log.
 *
 * <p>The market has a conventional order for every pair and it is not alphabetical: it runs EUR,
 * GBP, AUD, NZD, USD, and then everything else. So it is EUR/USD and never USD/EUR, and USD/BRL and
 * never BRL/USD. Quoting a pair backwards is not wrong arithmetically -- the inverse rate is a real
 * number -- but it is unreadable to anyone who trades, and it is how a spread ends up applied in
 * the wrong direction.
 */
public record CurrencyPair(CurrencyUnit base, CurrencyUnit quote) {

    /**
     * The market's ordering, strongest first. A currency earlier in this list is always the base.
     *
     * <p>Historical rather than logical: sterling and its descendants were quoted as "how many
     * dollars to a pound" long before the dollar became the reference, and the convention stuck.
     */
    private static final List<String> PRECEDENCE =
            List.of("EUR", "GBP", "AUD", "NZD", "USD", "CHF", "CAD");

    public CurrencyPair {
        Objects.requireNonNull(base, "base");
        Objects.requireNonNull(quote, "quote");
        if (base.equals(quote)) {
            throw new IllegalArgumentException(
                    "a pair of one currency with itself: " + base.code());
        }
    }

    public static CurrencyPair of(CurrencyUnit base, CurrencyUnit quote) {
        return new CurrencyPair(base, quote);
    }

    /** Parses {@code EUR/USD} or {@code EURUSD}. */
    public static CurrencyPair parse(String text) {
        Objects.requireNonNull(text, "text");
        String cleaned = text.replace("/", "").replace("-", "").toUpperCase();
        if (cleaned.length() != 6) {
            throw new IllegalArgumentException("a currency pair is six letters: " + text);
        }
        return new CurrencyPair(
                Currencies.of(cleaned.substring(0, 3)),
                Currencies.of(cleaned.substring(3)));
    }

    /**
     * The pair written the way the market writes it, whichever way round it was constructed.
     *
     * <p>Normalising matters because a rate store keyed on the pair must not hold USD/BRL and
     * BRL/USD as two independent entries that can drift apart.
     */
    public CurrencyPair conventional() {
        int baseRank = PRECEDENCE.indexOf(base.code());
        int quoteRank = PRECEDENCE.indexOf(quote.code());

        if (baseRank >= 0 && quoteRank >= 0) {
            return baseRank <= quoteRank ? this : inverted();
        }
        if (baseRank >= 0) {
            return this;
        }
        if (quoteRank >= 0) {
            return inverted();
        }
        // Neither is a major: alphabetical, so the pair has one canonical form rather than none.
        return base.code().compareTo(quote.code()) <= 0 ? this : inverted();
    }

    public boolean isConventional() {
        return equals(conventional());
    }

    public CurrencyPair inverted() {
        return new CurrencyPair(quote, base);
    }

    public boolean involves(CurrencyUnit currency) {
        return base.equals(currency) || quote.equals(currency);
    }

    /** The other currency of the pair. */
    public CurrencyUnit other(CurrencyUnit currency) {
        if (base.equals(currency)) {
            return quote;
        }
        if (quote.equals(currency)) {
            return base;
        }
        throw new IllegalArgumentException(currency.code() + " is not in " + this);
    }

    /**
     * The currency both pairs share, for building a cross rate.
     *
     * <p>Empty when they share none, and also empty when they share both -- two pairs over the same
     * two currencies do not cross, they are the same market.
     */
    public java.util.Optional<CurrencyUnit> commonWith(CurrencyPair other) {
        boolean sharesBase = other.involves(base);
        boolean sharesQuote = other.involves(quote);
        if (sharesBase && sharesQuote) {
            return java.util.Optional.empty();
        }
        if (sharesBase) {
            return java.util.Optional.of(base);
        }
        if (sharesQuote) {
            return java.util.Optional.of(quote);
        }
        return java.util.Optional.empty();
    }

    /** {@code EUR/USD}. */
    @Override
    public String toString() {
        return base.code() + "/" + quote.code();
    }
}
