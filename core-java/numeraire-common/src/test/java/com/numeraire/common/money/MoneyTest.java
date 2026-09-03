package com.numeraire.common.money;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MoneyTest {

    private static final CurrencyUnit BRL = Currencies.BRL;
    private static final CurrencyUnit JPY = Currencies.JPY;
    private static final CurrencyUnit KWD = Currencies.KWD;

    @Test
    @DisplayName("the minor unit is the currency's, not a hardcoded two digits")
    void minorUnitsFollowTheCurrency() {
        assertEquals(500L, Money.major(5, BRL).minorUnits());
        assertEquals(5L, Money.major(5, JPY).minorUnits(), "the yen has no minor unit");
        assertEquals(5000L, Money.major(5, KWD).minorUnits(), "the dinar has three digits");

        assertEquals("5.00 BRL", Money.major(5, BRL).toString());
        assertEquals("5 JPY", Money.major(5, JPY).toString());
        assertEquals("5.000 KWD", Money.major(5, KWD).toString());
    }

    @Test
    @DisplayName("a decimal that is not a whole minor unit is refused, not rounded")
    void refusesToRoundSilently() {
        assertEquals(1001L, Money.of("10.01", BRL).minorUnits());

        IllegalArgumentException refusal =
                assertThrows(IllegalArgumentException.class, () -> Money.of("10.005", BRL));
        assertTrue(refusal.getMessage().contains("rounding mode"),
                "the message should say how to round deliberately: " + refusal.getMessage());

        // And with a mode stated, it rounds the way the caller asked -- half-even, so 10.005 goes
        // to 10.00 and 10.015 goes to 10.02. Half-up would take both upward.
        assertEquals(1000L,
                Money.of(new BigDecimal("10.005"), BRL, RoundingMode.HALF_EVEN).minorUnits());
        assertEquals(1002L,
                Money.of(new BigDecimal("10.015"), BRL, RoundingMode.HALF_EVEN).minorUnits());
    }

    @Test
    @DisplayName("one yen is not one hundred yen")
    void theYenIsNotDollarsWithADifferentSymbol() {
        // The bug this guards against: code that assumes two decimals reads a stored 100 as 1.00.
        // In yen a stored 100 is one hundred yen, a hundredfold error in a live payment.
        assertEquals(new BigDecimal("100"), Money.ofMinor(100, JPY).toDecimal());
        assertEquals(new BigDecimal("1.00"), Money.ofMinor(100, BRL).toDecimal());
    }

    @Test
    @DisplayName("mixing currencies throws rather than producing a number")
    void currenciesDoNotMix() {
        Money reais = Money.major(10, BRL);
        Money dollars = Money.major(10, Currencies.USD);

        assertThrows(CurrencyMismatchException.class, () -> reais.plus(dollars));
        assertThrows(CurrencyMismatchException.class, () -> reais.minus(dollars));
        assertThrows(CurrencyMismatchException.class, () -> reais.compareTo(dollars));
        assertThrows(CurrencyMismatchException.class, () -> reais.isGreaterThan(dollars));
    }

    @Test
    @DisplayName("splitting loses nothing: the parts add back up to the original")
    void splitIsExact() {
        Money[] thirds = Money.major(10, BRL).split(3);
        assertEquals("3.34 BRL", thirds[0].toString());
        assertEquals("3.33 BRL", thirds[1].toString());
        assertEquals("3.33 BRL", thirds[2].toString());
        assertEquals(Money.major(10, BRL), Money.sum(BRL, thirds));
    }

    @Test
    @DisplayName("splitting a negative amount spreads the remainder downward")
    void splitHandlesNegatives() {
        // A refund split three ways must also total exactly, and the extra centavo has to go the
        // other way: -3.34 and not -3.32, or the parts sum to more than was taken.
        Money[] thirds = Money.major(-10, BRL).split(3);
        assertEquals("-3.34 BRL", thirds[0].toString());
        assertEquals(Money.major(-10, BRL), Money.sum(BRL, thirds));
    }

    @Test
    @DisplayName("allocation by weight is exact, and the remainder goes where it is most owed")
    void allocateIsExact() {
        // The canonical case: five centavos in the ratio 3:7 is 1.5 and 3.5 centavos. Truncation
        // gives 1 and 3, which is 4 -- a centavo short.
        Money[] parts = Money.ofMinor(5, BRL).allocate(3, 7);
        assertEquals(Money.ofMinor(5, BRL), Money.sum(BRL, parts));
        assertEquals(Money.ofMinor(2, BRL), parts[0]);
        assertEquals(Money.ofMinor(3, BRL), parts[1]);
    }

    @Test
    @DisplayName("no allocation of any amount by any weights ever loses a minor unit")
    void allocationNeverLoses() {
        // The property, not an example. Truncation-based allocation passes the 3:7 case above by
        // accident often enough that one example proves very little.
        Random random = new Random(20260831L);
        for (int trial = 0; trial < 20_000; trial++) {
            long amount = random.nextLong(-1_000_000L, 1_000_000L);
            long[] weights = new long[1 + random.nextInt(8)];
            boolean allZero = true;
            for (int i = 0; i < weights.length; i++) {
                weights[i] = random.nextLong(0L, 1000L);
                allZero &= weights[i] == 0L;
            }
            if (allZero) {
                weights[0] = 1L;
            }

            Money original = Money.ofMinor(amount, BRL);
            Money[] parts = original.allocate(weights);
            assertEquals(original, Money.sum(BRL, parts),
                    "allocation of " + amount + " by " + java.util.Arrays.toString(weights));
        }
    }

    @Test
    @DisplayName("arithmetic overflow throws instead of wrapping into a negative balance")
    void overflowIsNotSilent() {
        Money huge = Money.ofMinor(Long.MAX_VALUE, BRL);
        assertThrows(ArithmeticException.class, () -> huge.plus(Money.ofMinor(1, BRL)));
        assertThrows(ArithmeticException.class, () -> huge.times(2));
        assertThrows(ArithmeticException.class, () -> Money.major(Long.MAX_VALUE, BRL));
    }

    @Test
    @DisplayName("equality is by amount and currency, with no scale to disagree about")
    void equalityIsByValue() {
        assertEquals(Money.of("10.00", BRL), Money.major(10, BRL));
        assertEquals(Money.of("10.00", BRL).hashCode(), Money.major(10, BRL).hashCode());
        assertTrue(!Money.major(10, BRL).equals(Money.major(10, Currencies.USD)));
    }

    @Test
    @DisplayName("clamping applies a floor and a ceiling")
    void clampsIntoRange() {
        Money floor = Money.zero(BRL);
        Money ceiling = Money.major(100, BRL);
        assertEquals(floor, Money.major(-5, BRL).clamp(floor, ceiling));
        assertEquals(ceiling, Money.major(500, BRL).clamp(floor, ceiling));
        assertEquals(Money.major(50, BRL), Money.major(50, BRL).clamp(floor, ceiling));
    }

    @Test
    @DisplayName("the empty sum is zero of a stated currency")
    void emptySumIsZero() {
        assertEquals(Money.zero(BRL), Money.sum(BRL, java.util.List.of()));
        assertThrows(IllegalArgumentException.class, () -> Money.sum(java.util.List.of()));
    }
}
