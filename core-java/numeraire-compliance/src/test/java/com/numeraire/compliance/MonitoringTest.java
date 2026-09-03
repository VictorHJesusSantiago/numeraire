package com.numeraire.compliance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.compliance.monitoring.Structuring;
import com.numeraire.compliance.monitoring.Velocity;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class MonitoringTest {

    private static final Instant MONDAY = Instant.parse("2026-03-09T10:00:00Z");

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    @Nested
    class StructuringDetection {

        private final Structuring rule = Structuring.brazilianDefault();

        @Test
        @DisplayName("five payments just under the threshold, totalling above it, is the pattern")
        void catchesTheCanonicalCase() {
            // Two hundred thousand in five payments of forty-five. Each payment on its own is
            // unremarkable; the offence is the pattern.
            List<Structuring.Transaction> payments = new ArrayList<>();
            for (int day = 0; day < 5; day++) {
                payments.add(new Structuring.Transaction("TX-" + day, brl("45000.00"),
                        MONDAY.plus(Duration.ofDays(day)), "TERCEIRO LTDA"));
            }

            Structuring.Finding finding = rule.examine(payments, MONDAY.plus(Duration.ofDays(4)));

            assertTrue(finding.suspicious(), finding.signals().toString());
            assertEquals(3, finding.signalCount(), "all three signals fire");
            assertEquals(brl("225000.00"), finding.aggregate());
        }

        @Test
        @DisplayName("one signal alone is not an alert")
        void oneSignalIsNotEnough() {
            // A payroll bureau has aggregation and regularity and is not structuring. Requiring
            // signals together is what makes the queue workable.
            List<Structuring.Transaction> smallAndRegular = new ArrayList<>();
            for (int day = 0; day < 5; day++) {
                smallAndRegular.add(new Structuring.Transaction("TX-" + day, brl("1000.00"),
                        MONDAY.plus(Duration.ofDays(day)), "FORNECEDOR"));
            }

            Structuring.Finding finding =
                    rule.examine(smallAndRegular, MONDAY.plus(Duration.ofDays(4)));

            assertFalse(finding.suspicious(), finding.signals().toString());
            assertTrue(finding.signalCount() <= 1);
        }

        @Test
        @DisplayName("a single large payment is not structuring: it was reported")
        void oneLargePaymentIsNotStructuring() {
            // Someone who simply sends the money is not avoiding anything.
            List<Structuring.Transaction> single = List.of(
                    new Structuring.Transaction("TX-1", brl("200000.00"), MONDAY, "TERCEIRO"));

            assertFalse(rule.examine(single, MONDAY).suspicious());
        }

        @Test
        @DisplayName("the just-under band is what proximity means")
        void proximityBand() {
            assertTrue(rule.isJustUnderThreshold(brl("49000.00")));
            assertTrue(rule.isJustUnderThreshold(brl("40000.00")));
            assertFalse(rule.isJustUnderThreshold(brl("39999.99")), "below the band");
            assertFalse(rule.isJustUnderThreshold(brl("50000.00")), "at the threshold, reportable");
            assertFalse(rule.isJustUnderThreshold(brl("60000.00")));
        }

        @Test
        @DisplayName("payments outside the window do not count")
        void theWindowBounds() {
            List<Structuring.Transaction> spread = new ArrayList<>();
            for (int day = 0; day < 5; day++) {
                spread.add(new Structuring.Transaction("TX-" + day, brl("45000.00"),
                        MONDAY.plus(Duration.ofDays(day * 10L)), "TERCEIRO"));
            }

            Structuring.Finding finding = rule.examine(spread, MONDAY.plus(Duration.ofDays(40)));
            assertFalse(finding.suspicious(), "ten days apart is not a week");
            assertEquals(1, finding.count());
        }

        @Test
        @DisplayName("the window runs back from the latest transaction, not from the wall clock")
        void windowIsAnchoredToTheData() {
            // A rule anchored to "now" gives different answers on a re-run, which makes an alert
            // impossible to investigate.
            List<Structuring.Transaction> payments = new ArrayList<>();
            for (int day = 0; day < 4; day++) {
                payments.add(new Structuring.Transaction("TX-" + day, brl("45000.00"),
                        MONDAY.plus(Duration.ofDays(day)), "TERCEIRO"));
            }

            Structuring.Finding first = rule.examine(payments, MONDAY.plus(Duration.ofDays(3)));
            Structuring.Finding again = rule.examine(payments, MONDAY.plus(Duration.ofDays(3)));

            assertEquals(first.suspicious(), again.suspicious());
            assertEquals(first.aggregate(), again.aggregate());
            assertEquals(first.signalCount(), again.signalCount());
        }

        @Test
        @DisplayName("fewer than the minimum is not a pattern")
        void needsEnoughTransactions() {
            List<Structuring.Transaction> two = List.of(
                    new Structuring.Transaction("TX-1", brl("45000.00"), MONDAY, "X"),
                    new Structuring.Transaction("TX-2", brl("45000.00"),
                            MONDAY.plus(Duration.ofDays(1)), "X"));

            assertFalse(rule.examine(two, MONDAY.plus(Duration.ofDays(1))).suspicious());
        }

        @Test
        @DisplayName("irregular amounts near the threshold still aggregate")
        void aggregationWithoutRegularity() {
            // Two signals is the bar: proximity and aggregation, without the regularity. The
            // amounts have to be genuinely spread -- 41,000/47,500/44,000 deviate by only 7.5%
            // around their mean and count as regular, which is tighter than it looks.
            List<Structuring.Transaction> varied = List.of(
                    new Structuring.Transaction("TX-1", brl("41000.00"), MONDAY, "A"),
                    new Structuring.Transaction("TX-2", brl("49000.00"),
                            MONDAY.plus(Duration.ofDays(1)), "B"),
                    new Structuring.Transaction("TX-3", brl("42000.00"),
                            MONDAY.plus(Duration.ofDays(2)), "C"));

            Structuring.Finding finding = rule.examine(varied, MONDAY.plus(Duration.ofDays(2)));
            assertTrue(finding.suspicious(), finding.signals().toString());
            assertEquals(2, finding.signalCount());
        }

        @Test
        @DisplayName("a rule needs at least two transactions to describe a pattern")
        void refusesADegenerateRule() {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> new Structuring(brl("50000.00"), Duration.ofDays(7), 1));
        }
    }

    @Nested
    class VelocityRules {

        private final Velocity daily = Velocity.daily();

        @Test
        @DisplayName("the threshold is the account's own history, not a fixed amount")
        void thresholdsAreRelative() {
            // A fixed rule never fires for a pensioner and always fires for a wholesaler.
            List<Velocity.Movement> movements = List.of(
                    new Velocity.Movement("M1", brl("5000.00"), MONDAY, true, "A"),
                    new Velocity.Movement("M2", brl("5000.00"),
                            MONDAY.plus(Duration.ofHours(1)), true, "B"));

            Velocity.Profile profile = daily.profile(
                    movements, MONDAY.plus(Duration.ofHours(2)), List.of("A", "B"));

            assertEquals(brl("10000.00"), profile.total());
            assertTrue(daily.anomalies(profile, brl("500.00"), 5).size() > 0,
                    "twenty times a pensioner's usual");
            assertTrue(daily.anomalies(profile, brl("50000.00"), 5).isEmpty(),
                    "a fifth of a wholesaler's usual");
        }

        @Test
        @DisplayName("every recipient being new is its own signal")
        void allNewRecipients() {
            List<Velocity.Movement> movements = List.of(
                    new Velocity.Movement("M1", brl("100.00"), MONDAY, true, "NOVO-1"),
                    new Velocity.Movement("M2", brl("100.00"),
                            MONDAY.plus(Duration.ofMinutes(5)), true, "NOVO-2"),
                    new Velocity.Movement("M3", brl("100.00"),
                            MONDAY.plus(Duration.ofMinutes(10)), true, "NOVO-3"));

            Velocity.Profile profile = daily.profile(
                    movements, MONDAY.plus(Duration.ofHours(1)), List.of("CONHECIDO"));

            assertEquals(3, profile.distinctCounterparties());
            assertEquals(3, profile.newCounterparties());
            assertTrue(daily.anomalies(profile, brl("10000.00"), 5).stream()
                    .anyMatch(anomaly -> anomaly.contains("new to this account")));
        }

        @Test
        @DisplayName("inbound movements do not count towards outbound velocity")
        void directionMatters() {
            List<Velocity.Movement> movements = List.of(
                    new Velocity.Movement("IN", brl("50000.00"), MONDAY, false, "SALARIO"),
                    new Velocity.Movement("OUT", brl("100.00"),
                            MONDAY.plus(Duration.ofHours(1)), true, "MERCADO"));

            Velocity.Profile profile = daily.profile(
                    movements, MONDAY.plus(Duration.ofHours(2)), List.of("MERCADO"));

            assertEquals(1, profile.count());
            assertEquals(brl("100.00"), profile.total());
        }

        @Test
        @DisplayName("money in and straight out again is what a mule account looks like")
        void passThroughDetection() {
            // Invisible to any rule that watches only outbound volume.
            List<Velocity.Movement> mule = List.of(
                    new Velocity.Movement("IN", brl("20000.00"), MONDAY, false, "VITIMA"),
                    new Velocity.Movement("OUT-1", brl("9800.00"),
                            MONDAY.plus(Duration.ofMinutes(20)), true, "SAQUE-1"),
                    new Velocity.Movement("OUT-2", brl("9500.00"),
                            MONDAY.plus(Duration.ofMinutes(35)), true, "SAQUE-2"));

            assertTrue(daily.looksLikePassThrough(
                    mule, MONDAY.plus(Duration.ofHours(2)), Duration.ofHours(6)));
        }

        @Test
        @DisplayName("money that stays is not passing through")
        void moneyThatStays() {
            List<Velocity.Movement> ordinary = List.of(
                    new Velocity.Movement("IN", brl("20000.00"), MONDAY, false, "SALARIO"),
                    new Velocity.Movement("OUT", brl("500.00"),
                            MONDAY.plus(Duration.ofHours(3)), true, "MERCADO"));

            assertFalse(daily.looksLikePassThrough(
                    ordinary, MONDAY.plus(Duration.ofHours(6)), Duration.ofHours(6)));
        }

        @Test
        @DisplayName("money held for days is not passing through either")
        void heldTooLong() {
            List<Velocity.Movement> slow = List.of(
                    new Velocity.Movement("IN", brl("20000.00"), MONDAY, false, "X"),
                    new Velocity.Movement("OUT", brl("19500.00"),
                            MONDAY.plus(Duration.ofHours(20)), true, "Y"));

            Velocity wide = new Velocity(Duration.ofDays(2));
            assertFalse(wide.looksLikePassThrough(
                    slow, MONDAY.plus(Duration.ofDays(1)), Duration.ofHours(6)));
        }

        @Test
        @DisplayName("outbound before inbound is the account's own money")
        void outboundFirstIsNotPassThrough() {
            List<Velocity.Movement> ownMoney = List.of(
                    new Velocity.Movement("OUT", brl("19500.00"), MONDAY, true, "Y"),
                    new Velocity.Movement("IN", brl("20000.00"),
                            MONDAY.plus(Duration.ofHours(2)), false, "X"));

            assertFalse(daily.looksLikePassThrough(
                    ownMoney, MONDAY.plus(Duration.ofHours(4)), Duration.ofHours(6)));
        }

        @Test
        @DisplayName("an empty window profiles as empty rather than failing")
        void emptyWindows() {
            Velocity.Profile profile = daily.profile(List.of(), MONDAY, List.of());
            assertEquals(0, profile.count());
            assertTrue(daily.anomalies(profile, brl("1000.00"), 5).isEmpty());
            assertFalse(daily.looksLikePassThrough(List.of(), MONDAY, Duration.ofHours(6)));
        }
    }
}
