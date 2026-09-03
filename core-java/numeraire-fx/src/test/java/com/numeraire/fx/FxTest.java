package com.numeraire.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class FxTest {

    private static final Instant NOW = Instant.parse("2026-03-10T14:32:00Z");
    private static final CurrencyPair USD_BRL =
            CurrencyPair.of(Currencies.USD, Currencies.BRL);

    private static FxQuote usdBrl() {
        return FxQuote.of(USD_BRL, "5.48", "5.52", NOW);
    }

    @Nested
    class Pairs {

        @Test
        @DisplayName("the market's order is not alphabetical")
        void usesMarketPrecedence() {
            // EUR before GBP before USD, and everything before the rest. Sterling was quoted as
            // dollars-to-the-pound long before the dollar became the reference, and it stuck.
            assertEquals("EUR/USD",
                    CurrencyPair.parse("USDEUR").conventional().toString());
            assertEquals("GBP/USD",
                    CurrencyPair.parse("USDGBP").conventional().toString());
            assertEquals("USD/BRL",
                    CurrencyPair.parse("BRLUSD").conventional().toString());
            assertEquals("EUR/GBP",
                    CurrencyPair.parse("GBPEUR").conventional().toString());
        }

        @Test
        @DisplayName("a pair of two minor currencies still has one canonical form")
        void normalisesMinorPairs() {
            // Neither is in the precedence list, so alphabetical -- the point being that a rate
            // store must not hold the same market under two keys that can drift apart.
            assertEquals(CurrencyPair.parse("ARSCLP").conventional(),
                    CurrencyPair.parse("CLPARS").conventional());
        }

        @Test
        @DisplayName("parsing accepts both written forms")
        void parsesBothForms() {
            assertEquals(CurrencyPair.parse("EUR/USD"), CurrencyPair.parse("EURUSD"));
            assertThrows(IllegalArgumentException.class, () -> CurrencyPair.parse("EUR"));
            assertThrows(IllegalArgumentException.class, () -> CurrencyPair.parse("USDUSD"));
        }

        @Test
        @DisplayName("two pairs over the same two currencies do not cross")
        void identicalPairsDoNotCross() {
            // They are the same market, not two legs of one.
            CurrencyPair left = CurrencyPair.parse("EURUSD");
            CurrencyPair right = CurrencyPair.parse("USDEUR");
            assertTrue(left.commonWith(right).isEmpty());

            assertEquals(Currencies.USD,
                    CurrencyPair.parse("EURUSD").commonWith(CurrencyPair.parse("USDBRL"))
                            .orElseThrow());
        }
    }

    @Nested
    class Quotes {

        @Test
        @DisplayName("a crossed quote is refused as the data error it always is")
        void refusesCrossedQuotes() {
            // A maker buying higher than it sells is free money for whoever notices first.
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> FxQuote.of(USD_BRL, "5.52", "5.48", NOW));
            assertTrue(refusal.getMessage().contains("crossed"), refusal.getMessage());
        }

        @Test
        @DisplayName("inverting swaps the sides as well as taking the reciprocal")
        void invertingSwapsSides() {
            // The reciprocal of the ask becomes the bid. Inverting both in place produces a crossed
            // quote, and the constructor's check is exactly what catches that mistake.
            FxQuote inverted = usdBrl().inverted();

            assertEquals("BRL/USD", inverted.pair().toString());
            assertTrue(inverted.bid().compareTo(inverted.ask()) < 0, "still a valid quote");
            assertEquals(0, inverted.bid().multiply(new BigDecimal("5.52"))
                    .setScale(6, RoundingMode.HALF_EVEN)
                    .compareTo(BigDecimal.ONE.setScale(6)),
                    "the new bid is one over the old ask");
        }

        @Test
        @DisplayName("inverting twice returns the original quote")
        void invertingRoundTrips() {
            FxQuote original = usdBrl();
            FxQuote twice = original.inverted().inverted();

            assertEquals(original.pair(), twice.pair());
            assertEquals(0, original.bid().compareTo(
                    twice.bid().setScale(2, RoundingMode.HALF_EVEN)));
            assertEquals(0, original.ask().compareTo(
                    twice.ask().setScale(2, RoundingMode.HALF_EVEN)));
        }

        @Test
        @DisplayName("the spread is reported in basis points, which is how quotes are compared")
        void reportsTheSpread() {
            FxQuote quote = usdBrl();
            assertEquals(0, quote.mid().compareTo(new BigDecimal("5.50")));
            assertEquals(0, quote.spread().compareTo(new BigDecimal("0.04")));

            // 0.04 over 5.50 is 72.7 basis points.
            assertEquals(0, quote.spreadBasisPoints().setScale(1, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("72.7")), "got " + quote.spreadBasisPoints());
        }

        @Test
        @DisplayName("a quote built from a mid and a spread has that spread")
        void buildsFromMid() {
            FxQuote quote = FxQuote.fromMid(USD_BRL, new BigDecimal("5.50"), 50, NOW);
            assertEquals(0, quote.spreadBasisPoints().setScale(2, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("50.00")), "got " + quote.spreadBasisPoints());
            assertEquals(0, quote.mid().setScale(4, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("5.5000")));
        }

        @Test
        @DisplayName("a stale quote is not fresh, and honouring one is a free option")
        void staleness() {
            FxQuote quote = usdBrl();
            assertTrue(quote.isFreshAt(NOW.plusSeconds(10), Duration.ofSeconds(30)));
            assertFalse(quote.isFreshAt(NOW.plusSeconds(31), Duration.ofSeconds(30)));
        }
    }

    @Nested
    class Conversion {

        @Test
        @DisplayName("the customer gets the side of the quote that is against them")
        void appliesTheCorrectSide() {
            // Selling dollars: the maker pays its bid, 5.48. There is no parameter for the
            // direction, because a parameter is eventually passed wrongly and the whole spread
            // moves to the wrong party.
            FxQuote quote = usdBrl();

            Money sellingDollars = quote.convert(
                    Money.major(100, Currencies.USD), RoundingMode.HALF_EVEN);
            assertEquals(Money.of("548.00", Currencies.BRL), sellingDollars);

            // Buying dollars with reais: the maker charges its ask, 5.52, so 552 reais buys 100
            // dollars and not 100.73.
            Money buyingDollars = quote.convert(
                    Money.of("552.00", Currencies.BRL), RoundingMode.HALF_EVEN);
            assertEquals(Money.of("100.00", Currencies.USD), buyingDollars);
        }

        @Test
        @DisplayName("a round trip through both sides loses the spread, and never gains")
        void theSpreadIsAlwaysPaid() {
            // The property: converting out and back can only lose. If any rounding let it gain,
            // the bank has an arbitrage against itself that a script would find in minutes.
            FxQuote quote = usdBrl();
            for (long amount = 1; amount <= 5_000; amount++) {
                Money start = Money.ofMinor(amount * 100, Currencies.USD);
                Money back = quote.convert(
                        quote.convert(start, RoundingMode.HALF_EVEN), RoundingMode.HALF_EVEN);

                assertTrue(back.isLessThanOrEqual(start),
                        "a round trip gained money: " + start + " became " + back);
            }
        }

        @Test
        @DisplayName("currencies with different minor units convert correctly")
        void handlesDifferentMinorUnits() {
            // The yen has no minor unit and the real has two, so the factor between their minor-unit
            // counts is a hundred. Multiplying the raw counts is out by a power of ten.
            CurrencyPair brlJpy = CurrencyPair.of(Currencies.BRL, Currencies.JPY);
            FxQuote quote = FxQuote.of(brlJpy, "27.00", "28.00", NOW);

            Money yen = quote.convert(Money.major(100, Currencies.BRL), RoundingMode.HALF_EVEN);
            assertEquals(Money.major(2700, Currencies.JPY), yen,
                    "one hundred reais is 2,700 yen, not 27 and not 270,000");

            Money reais = quote.convert(Money.major(2800, Currencies.JPY), RoundingMode.HALF_EVEN);
            assertEquals(Money.of("100.00", Currencies.BRL), reais);
        }

        @Test
        @DisplayName("converting a currency the pair does not contain is refused")
        void refusesForeignCurrencies() {
            assertThrows(IllegalArgumentException.class,
                    () -> usdBrl().convert(Money.major(10, Currencies.EUR), RoundingMode.HALF_EVEN));
        }

        @Test
        @DisplayName("the mid rate is available for valuation and is not a trading price")
        void midIsForValuation() {
            FxQuote quote = usdBrl();
            Money atMid = quote.convertAtMid(Money.major(100, Currencies.USD), RoundingMode.HALF_EVEN);
            Money atBid = quote.convert(Money.major(100, Currencies.USD), RoundingMode.HALF_EVEN);

            assertEquals(Money.of("550.00", Currencies.BRL), atMid);
            assertTrue(atMid.isGreaterThan(atBid), "nobody trades at the mid");
        }
    }

    @Nested
    class Crosses {

        @Test
        @DisplayName("a pair nobody quotes is built through the one they share")
        void buildsACross() {
            // No liquid market in reais against yen. Both legs go through the dollar.
            FxQuote usdBrl = FxQuote.of(USD_BRL, "5.48", "5.52", NOW);
            FxQuote usdJpy = FxQuote.of(
                    CurrencyPair.of(Currencies.USD, Currencies.JPY), "150.00", "151.00", NOW);

            FxQuote brlJpy = CrossRate.cross(usdBrl.inverted(), usdJpy,
                    Currencies.BRL, Currencies.JPY);

            assertEquals("BRL/JPY", brlJpy.pair().toString());
            // The cross bid is (1/5.52) * 150 = 27.17; the ask is (1/5.48) * 151 = 27.55.
            assertEquals(0, brlJpy.bid().setScale(2, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("27.17")), "got " + brlJpy.bid());
            assertEquals(0, brlJpy.ask().setScale(2, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("27.55")), "got " + brlJpy.ask());
        }

        @Test
        @DisplayName("the spreads compound, so the cross is wider than either leg")
        void spreadsCompound() {
            // Computing the cross from two mid rates and applying one spread understates the cost,
            // and the difference comes out of the bank on every trade.
            FxQuote usdBrl = FxQuote.fromMid(USD_BRL, new BigDecimal("5.50"), 20, NOW);
            FxQuote usdJpy = FxQuote.fromMid(
                    CurrencyPair.of(Currencies.USD, Currencies.JPY),
                    new BigDecimal("150.00"), 20, NOW);

            FxQuote cross = CrossRate.cross(usdBrl.inverted(), usdJpy,
                    Currencies.BRL, Currencies.JPY);

            BigDecimal crossSpread = cross.spreadBasisPoints();
            assertTrue(crossSpread.compareTo(new BigDecimal("39")) > 0
                            && crossSpread.compareTo(new BigDecimal("41")) < 0,
                    "two legs of 20 basis points cross to about 40, got " + crossSpread);
        }

        @Test
        @DisplayName("a cross is only as fresh as its stalest leg")
        void takesTheOlderTimestamp() {
            // Reporting the newer timestamp would make a stale rate look current, which is exactly
            // the thing a freshness check exists to prevent.
            FxQuote older = FxQuote.of(USD_BRL, "5.48", "5.52", NOW.minusSeconds(60));
            FxQuote newer = FxQuote.of(
                    CurrencyPair.of(Currencies.USD, Currencies.JPY), "150.00", "151.00", NOW);

            FxQuote cross = CrossRate.cross(older.inverted(), newer,
                    Currencies.BRL, Currencies.JPY);
            assertEquals(NOW.minusSeconds(60), cross.takenAt());
            assertFalse(cross.isFreshAt(NOW, Duration.ofSeconds(30)));
        }

        @Test
        @DisplayName("quotes with no currency in common cannot be crossed")
        void refusesUnrelatedQuotes() {
            FxQuote usdBrl = FxQuote.of(USD_BRL, "5.48", "5.52", NOW);
            FxQuote eurGbp = FxQuote.of(
                    CurrencyPair.of(Currencies.EUR, Currencies.GBP), "0.84", "0.85", NOW);

            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> CrossRate.cross(usdBrl, eurGbp));
            assertTrue(refusal.getMessage().contains("share no currency"), refusal.getMessage());
        }
    }
}
