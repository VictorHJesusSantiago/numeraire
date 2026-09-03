package com.numeraire.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ForwardTest {

    private static final LocalDate SPOT = LocalDate.of(2026, 3, 12);
    private static final CurrencyPair USD_BRL =
            CurrencyPair.of(Currencies.USD, Currencies.BRL);

    @Nested
    class Forwards {

        /** Dollars at 5 percent, reais at 12 percent, spot 5.50, one year. */
        private ForwardPoints oneYear() {
            return ForwardPoints.of(USD_BRL, new BigDecimal("5.50"),
                    new BigDecimal("0.05"), new BigDecimal("0.12"), SPOT, SPOT.plusDays(360));
        }

        @Test
        @DisplayName("the forward is arbitrage, not a forecast")
        void coveredInterestParity() {
            // spot * (1 + quote * t) / (1 + base * t) = 5.50 * 1.12 / 1.05 = 5.8667.
            BigDecimal outright = oneYear().outright();

            assertEquals(0, outright.setScale(4, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("5.8667")), "got " + outright);
        }

        @Test
        @DisplayName("the higher-yielding currency trades at a discount, which is not a prediction")
        void higherRateMeansDiscount() {
            // The real yields more than the dollar, so a dollar for delivery in a year costs more
            // reais. A treasury reading that as the market predicting a weaker real has misread a
            // mechanical consequence of the rate difference.
            ForwardPoints forward = oneYear();

            assertTrue(forward.baseAtPremium(), "the dollar is the lower-yielding currency");
            assertFalse(forward.baseAtDiscount());
            assertTrue(forward.points().signum() > 0);

            // Reverse the rates and the sign reverses with them.
            ForwardPoints reversed = ForwardPoints.of(USD_BRL, new BigDecimal("5.50"),
                    new BigDecimal("0.12"), new BigDecimal("0.05"), SPOT, SPOT.plusDays(360));
            assertTrue(reversed.baseAtDiscount());
        }

        @Test
        @DisplayName("the annualised cost is approximately the rate differential")
        void costIsTheDifferential() {
            // The whole point of covered interest parity: hedging costs what the rate difference
            // costs, and nothing else.
            BigDecimal cost = oneYear().annualisedCost();
            BigDecimal differential = new BigDecimal("0.12").subtract(new BigDecimal("0.05"));

            assertTrue(cost.subtract(differential).abs().compareTo(new BigDecimal("0.005")) < 0,
                    "the cost " + cost + " should be near the differential " + differential);
        }

        @Test
        @DisplayName("equal rates give a forward at spot")
        void equalRatesNoPoints() {
            ForwardPoints flat = ForwardPoints.of(USD_BRL, new BigDecimal("5.50"),
                    new BigDecimal("0.08"), new BigDecimal("0.08"), SPOT, SPOT.plusDays(360));

            assertEquals(0, flat.points().setScale(8, RoundingMode.HALF_EVEN)
                    .compareTo(BigDecimal.ZERO), "got " + flat.points());
        }

        @Test
        @DisplayName("the points grow with the tenor")
        void pointsGrowWithTime() {
            BigDecimal previous = BigDecimal.ZERO;
            for (int days : new int[] {30, 90, 180, 360, 720}) {
                BigDecimal points = ForwardPoints.of(USD_BRL, new BigDecimal("5.50"),
                        new BigDecimal("0.05"), new BigDecimal("0.12"),
                        SPOT, SPOT.plusDays(days)).points();
                assertTrue(points.compareTo(previous) > 0,
                        "the points fell at " + days + " days");
                previous = points;
            }
        }

        @Test
        @DisplayName("a forward converts at its own rate, not at spot")
        void convertsAtTheForward() {
            ForwardPoints forward = oneYear();
            Money reais = forward.convert(
                    Money.major(1000, Currencies.USD), RoundingMode.HALF_EVEN);

            assertEquals(Money.of("5866.67", Currencies.BRL), reais);
            assertTrue(reais.isGreaterThan(Money.of("5500.00", Currencies.BRL)));
        }

        @Test
        @DisplayName("a value date before spot is not a forward")
        void refusesBackwardsDates() {
            assertThrows(IllegalArgumentException.class, () -> ForwardPoints.of(
                    USD_BRL, new BigDecimal("5.50"), new BigDecimal("0.05"),
                    new BigDecimal("0.12"), SPOT, SPOT.minusDays(1)));
        }

        @Test
        @DisplayName("a currency the pair does not contain is refused")
        void refusesForeignCurrencies() {
            assertThrows(IllegalArgumentException.class, () -> oneYear().convert(
                    Money.major(100, Currencies.EUR), RoundingMode.HALF_EVEN));
        }
    }

    @Nested
    class HerstattRisk {

        private SettlementRisk yenDollar() {
            return new SettlementRisk(
                    CurrencyPair.of(Currencies.USD, Currencies.JPY),
                    Money.major(150_000_000, Currencies.JPY),
                    Money.major(1_000_000, Currencies.USD),
                    LocalDate.of(2026, 3, 12),
                    false);
        }

        @Test
        @DisplayName("the exposure is the full principal, not a market movement")
        void exposureIsThePrincipal() {
            // What makes it different from every other fx risk: a bank losing on a rate move loses
            // a percentage, and a bank caught here loses everything it paid.
            SettlementRisk risk = yenDollar();

            assertEquals(Money.major(150_000_000, Currencies.JPY), risk.exposure());
            assertTrue(risk.exposureHours() > 0);
        }

        @Test
        @DisplayName("the window is a function of the currencies, not of the counterparty")
        void timeZonesDecideTheWindow() {
            // The gap between a Tokyo afternoon and a New York afternoon is the same whoever is on
            // the other side. Thirteen hours in March, because New York is already on daylight
            // saving and Tokyo has none.
            SettlementRisk risk = yenDollar();

            assertEquals(13, risk.exposureHours());
            assertFalse(risk.legsOverlap());
        }

        @Test
        @DisplayName("currencies in the same region overlap and the window nearly closes")
        void nearbyZonesOverlap() {
            SettlementRisk euroSterling = new SettlementRisk(
                    CurrencyPair.of(Currencies.EUR, Currencies.GBP),
                    Money.major(1_000_000, Currencies.EUR),
                    Money.major(850_000, Currencies.GBP),
                    LocalDate.of(2026, 3, 12),
                    false);

            assertTrue(euroSterling.legsOverlap());
            assertTrue(euroSterling.exposureHours() <= 8);
        }

        @Test
        @DisplayName("payment-versus-payment closes the window entirely")
        void pvpRemovesTheExposure() {
            // The two legs become conditional on each other, so neither happens unless both do.
            // Netting reduces the amount; only PvP closes the window.
            SettlementRisk settled = yenDollar().throughPvp();

            assertEquals(Money.zero(Currencies.JPY), settled.exposure());
            assertEquals(0, settled.exposureHours());
            assertTrue(settled.assessment(Money.major(1, Currencies.JPY))
                    .contains("never at risk"));
        }

        @Test
        @DisplayName("a material trade with a real window should be routed through PvP")
        void routingDecision() {
            // "We always use CLS where we can" is not a control until something checks.
            SettlementRisk risk = yenDollar();
            Money threshold = Money.major(10_000_000, Currencies.JPY);

            assertTrue(risk.shouldUsePvp(threshold));
            assertFalse(risk.throughPvp().shouldUsePvp(threshold));

            SettlementRisk small = new SettlementRisk(
                    CurrencyPair.of(Currencies.USD, Currencies.JPY),
                    Money.major(1_000_000, Currencies.JPY),
                    Money.major(6_600, Currencies.USD),
                    LocalDate.of(2026, 3, 12), false);
            assertFalse(small.shouldUsePvp(threshold), "below the materiality threshold");
        }

        @Test
        @DisplayName("the assessment says what a risk report says")
        void assessment() {
            String assessment = yenDollar().assessment(Money.major(10_000_000, Currencies.JPY));
            assertTrue(assessment.contains("full principal"), assessment);
            assertTrue(assessment.contains("13 hours"), assessment);
        }

        @Test
        @DisplayName("daylight saving moves the window by an hour, twice a year")
        void daylightSavingMovesTheWindow() {
            // The exposure is not a constant. New York is on standard time in January and daylight
            // saving in July, and Tokyo has neither -- so the same trade carries a different window
            // depending on the date.
            SettlementRisk winter = new SettlementRisk(
                    CurrencyPair.of(Currencies.USD, Currencies.JPY),
                    Money.major(150_000_000, Currencies.JPY),
                    Money.major(1_000_000, Currencies.USD),
                    LocalDate.of(2026, 1, 15), false);
            SettlementRisk summer = new SettlementRisk(
                    CurrencyPair.of(Currencies.USD, Currencies.JPY),
                    Money.major(150_000_000, Currencies.JPY),
                    Money.major(1_000_000, Currencies.USD),
                    LocalDate.of(2026, 7, 15), false);

            assertEquals(14, winter.exposureHours());
            assertEquals(13, summer.exposureHours());
        }

        @Test
        @DisplayName("each currency settles in its own payment system's time zone")
        void zones() {
            assertEquals("Asia/Tokyo", SettlementRisk.settlementZone("JPY").getId());
            assertEquals("America/New_York", SettlementRisk.settlementZone("USD").getId());
            assertEquals("America/Sao_Paulo", SettlementRisk.settlementZone("BRL").getId());
            assertEquals("Europe/Berlin", SettlementRisk.settlementZone("EUR").getId());
            assertEquals("UTC", SettlementRisk.settlementZone("XAU").getId());
        }
    }
}
