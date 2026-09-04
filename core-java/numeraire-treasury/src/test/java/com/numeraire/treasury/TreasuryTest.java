package com.numeraire.treasury;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TreasuryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static Money usd(String amount) {
        return Money.of(amount, Currencies.USD);
    }

    @Nested
    class TheLadder {

        @Test
        @DisplayName("the cumulative gap is what matters, not the gap in any one bucket")
        void cumulativeIsWhatMatters() {
            // A bank with a large negative overnight gap and a large positive three-month one is
            // not fine on average: it has to survive the overnight bucket to reach the other.
            LiquidityLadder ladder = new LiquidityLadder(Currencies.BRL, TODAY)
                    .outflow("captacao interbancaria", brl("500000000.00"), TODAY)
                    .inflow("carteira de credito", brl("900000000.00"), TODAY.plusMonths(2));

            assertEquals(brl("-500000000.00"),
                    ladder.gap(LiquidityLadder.Bucket.OVERNIGHT));
            assertEquals(brl("400000000.00"),
                    ladder.cumulativeGap(LiquidityLadder.Bucket.UP_TO_THREE_MONTHS));

            assertFalse(ladder.isPositiveThroughout());
            assertEquals(LiquidityLadder.Bucket.OVERNIGHT, ladder.firstShortfall().orElseThrow());
            assertEquals(brl("500000000.00"), ladder.worstShortfall());
        }

        @Test
        @DisplayName("a ladder positive at every point has no shortfall")
        void healthyLadder() {
            LiquidityLadder ladder = new LiquidityLadder(Currencies.BRL, TODAY)
                    .inflow("caixa", brl("100000000.00"), TODAY)
                    .outflow("deposito a prazo", brl("50000000.00"), TODAY.plusMonths(4))
                    .inflow("titulos", brl("80000000.00"), TODAY.plusMonths(2));

            assertTrue(ladder.isPositiveThroughout());
            assertTrue(ladder.firstShortfall().isEmpty());
            assertEquals(Money.zero(Currencies.BRL), ladder.worstShortfall());
        }

        @Test
        @DisplayName("demand deposits go in at their behavioural maturity, not their contractual one")
        void behaviouralMaturity() {
            // A ladder built on contractual dates alone shows a bank about to fail every day,
            // which is why nobody would act on it.
            LiquidityLadder ladder = new LiquidityLadder(Currencies.BRL, TODAY)
                    .inflow("caixa", brl("300000000.00"), TODAY)
                    .demandDeposits("depositos a vista", brl("1000000000.00"),
                            new BigDecimal("0.20"));

            // Twenty percent leaves within a month; the core sits two years out.
            assertEquals(brl("-200000000.00"), ladder.gap(LiquidityLadder.Bucket.UP_TO_MONTH));
            assertEquals(brl("-800000000.00"), ladder.gap(LiquidityLadder.Bucket.BEYOND_YEAR));
            assertEquals(brl("300000000.00"), ladder.gap(LiquidityLadder.Bucket.OVERNIGHT));
        }

        @Test
        @DisplayName("dates fall into the buckets the market reports in")
        void buckets() {
            assertEquals(LiquidityLadder.Bucket.OVERNIGHT, LiquidityLadder.Bucket.of(0));
            assertEquals(LiquidityLadder.Bucket.OVERNIGHT, LiquidityLadder.Bucket.of(1));
            assertEquals(LiquidityLadder.Bucket.UP_TO_WEEK, LiquidityLadder.Bucket.of(7));
            assertEquals(LiquidityLadder.Bucket.UP_TO_MONTH, LiquidityLadder.Bucket.of(30));
            assertEquals(LiquidityLadder.Bucket.UP_TO_YEAR, LiquidityLadder.Bucket.of(365));
            assertEquals(LiquidityLadder.Bucket.BEYOND_YEAR, LiquidityLadder.Bucket.of(366));
        }

        @Test
        @DisplayName("a position is a positive amount and the direction is a flag")
        void positionsArePositive() {
            assertThrows(IllegalArgumentException.class, () -> new LiquidityLadder.Position(
                    "x", brl("-1.00"), TODAY, true));
        }

        @Test
        @DisplayName("it renders as the columns a treasurer reads")
        void renders() {
            LiquidityLadder ladder = new LiquidityLadder(Currencies.BRL, TODAY)
                    .outflow("captacao", brl("500000.00"), TODAY)
                    .inflow("credito", brl("900000.00"), TODAY.plusMonths(2));

            String rendered = ladder.render();
            assertTrue(rendered.contains("overnight"));
            assertTrue(rendered.contains("cumulative"));
            assertTrue(rendered.contains("-500000.00"));
        }
    }

    @Nested
    class TheReserveRequirement {

        private final ReserveRequirement rule =
                ReserveRequirement.brazil(brl("500000000.00"));

        @Test
        @DisplayName("the exemption comes off the base before the rate, not off the result")
        void exemptionAppliesToTheBase() {
            // Deducting it afterwards gives a different and smaller number.
            ReserveRequirement.DepositBase base = new ReserveRequirement.DepositBase(
                    brl("1500000000.00"), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL));

            // (1,500m - 500m) * 20% = 200m.
            assertEquals(brl("200000000.00"), rule.required(base));
        }

        @Test
        @DisplayName("a bank below the exemption owes nothing on demand deposits")
        void smallBanksAreExempt() {
            // The exemption exists so the requirement does not fall hardest on the banks least able
            // to bear it.
            ReserveRequirement.DepositBase small = new ReserveRequirement.DepositBase(
                    brl("300000000.00"), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL));

            assertEquals(Money.zero(Currencies.BRL), rule.required(small));
            assertEquals(0, rule.effectiveRate(small).compareTo(BigDecimal.ZERO));
        }

        @Test
        @DisplayName("each deposit type carries its own rate")
        void ratesDifferByType() {
            ReserveRequirement.DepositBase base = new ReserveRequirement.DepositBase(
                    brl("500000000.00"), brl("1000000000.00"), brl("1000000000.00"));

            // Demand is fully exempt here; savings at 20% and term at 17%.
            assertEquals(brl("370000000.00"), rule.required(base));
        }

        @Test
        @DisplayName("compliance is the average over the period, not every single day")
        void averagingIsTheRule() {
            // What makes the overnight interbank market work: a bank short today borrows rather
            // than selling assets, and the lender is a bank that is long.
            ReserveRequirement.DepositBase base = new ReserveRequirement.DepositBase(
                    brl("1500000000.00"), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL));

            List<ReserveRequirement.DailyBalance> balances = List.of(
                    new ReserveRequirement.DailyBalance(TODAY, brl("150000000.00")),
                    new ReserveRequirement.DailyBalance(TODAY.plusDays(1), brl("250000000.00")));

            ReserveRequirement.Compliance compliance = rule.assess(base, balances);

            assertEquals(brl("200000000.00"), compliance.averageHeld());
            assertTrue(compliance.isCompliant(), "the average meets the requirement");
            assertTrue(compliance.dippedIntraPeriod(), "and it was below on one of the days");
            assertEquals(1, compliance.daysBelowRequirement().size());
        }

        @Test
        @DisplayName("an average below the requirement is a deficiency however good the best day was")
        void averageBelowIsABreach() {
            ReserveRequirement.DepositBase base = new ReserveRequirement.DepositBase(
                    brl("1500000000.00"), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL));

            List<ReserveRequirement.DailyBalance> balances = List.of(
                    new ReserveRequirement.DailyBalance(TODAY, brl("100000000.00")),
                    new ReserveRequirement.DailyBalance(TODAY.plusDays(1), brl("260000000.00")));

            ReserveRequirement.Compliance compliance = rule.assess(base, balances);

            assertEquals(brl("180000000.00"), compliance.averageHeld());
            assertFalse(compliance.isCompliant());
            assertEquals(brl("20000000.00"), compliance.deficiency());
        }

        @Test
        @DisplayName("excess reserve is money earning nothing")
        void excessIsACost() {
            // Demand deposit reserves are unremunerated, so a treasury that never dips is holding
            // more than it needs.
            ReserveRequirement.DepositBase base = new ReserveRequirement.DepositBase(
                    brl("1500000000.00"), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL));

            ReserveRequirement.Compliance compliance = rule.assess(base, List.of(
                    new ReserveRequirement.DailyBalance(TODAY, brl("300000000.00"))));

            assertEquals(brl("100000000.00"), compliance.excess());
            assertFalse(compliance.dippedIntraPeriod());
        }

        @Test
        @DisplayName("a period with no days cannot be assessed")
        void refusesAnEmptyPeriod() {
            assertThrows(IllegalArgumentException.class, () -> rule.assess(
                    new ReserveRequirement.DepositBase(brl("1000000000.00"),
                            Money.zero(Currencies.BRL), Money.zero(Currencies.BRL)),
                    List.of()));
        }
    }

    @Nested
    class Nostro {

        private NostroReconciliation account() {
            return new NostroReconciliation("CHASUS33", usd("1250000.00"), usd("1200000.00"), TODAY);
        }

        @Test
        @DisplayName("the two sides are never equal, and items in transit explain the difference")
        void differenceIsNormal() {
            // A reconciliation is not the search for a zero; it is the search for a difference
            // fully explained by items whose age is reasonable.
            NostroReconciliation account = account()
                    .ours(new NostroReconciliation.Item("PMT-001", usd("50000.00"),
                            TODAY.minusDays(1), false));

            assertEquals(usd("50000.00"), account.difference());
            assertEquals(1, account.unmatched().size());
            assertTrue(account.isReconciled(), "the in-transit item explains it exactly");
            assertTrue(account.findings().isEmpty());
        }

        @Test
        @DisplayName("what the items do not explain is money genuinely missing")
        void unexplainedIsTheNumberThatMatters() {
            NostroReconciliation account = account()
                    .ours(new NostroReconciliation.Item("PMT-001", usd("30000.00"),
                            TODAY.minusDays(1), false));

            assertEquals(usd("20000.00"), account.unexplained());
            assertFalse(account.isReconciled());
            assertTrue(account.findings().get(0).contains("unexplained"),
                    account.findings().toString());
        }

        @Test
        @DisplayName("age is the signal, not size")
        void ageIsTheSignal() {
            // A large item outstanding for one day is a payment in flight. A small one outstanding
            // for ninety days is what a fraud looks like.
            NostroReconciliation account = new NostroReconciliation(
                    "CHASUS33", usd("1000500.00"), usd("1000000.00"), TODAY)
                    .ours(new NostroReconciliation.Item("PMT-OLD", usd("500.00"),
                            TODAY.minusDays(90), false));

            assertTrue(account.isReconciled(), "it balances");
            assertEquals(1, account.stale().size(), "and it is still a problem");
            assertEquals(NostroReconciliation.Severity.STALE,
                    account.unmatched().get(0).severity());
            assertTrue(account.findings().get(0).contains("possible loss"),
                    account.findings().toString());
        }

        @Test
        @DisplayName("the three ages are in transit, ageing and stale")
        void severityBands() {
            NostroReconciliation account = new NostroReconciliation(
                    "CHASUS33", usd("1000000.00"), usd("1000000.00"), TODAY)
                    .ours(new NostroReconciliation.Item("A", usd("100.00"),
                            TODAY.minusDays(2), false))
                    .ours(new NostroReconciliation.Item("B", usd("100.00"),
                            TODAY.minusDays(10), false))
                    .ours(new NostroReconciliation.Item("C", usd("100.00"),
                            TODAY.minusDays(60), false));

            List<NostroReconciliation.Unmatched> unmatched = new ArrayList<>(account.unmatched());
            assertEquals(NostroReconciliation.Severity.IN_TRANSIT, unmatched.get(0).severity());
            assertEquals(NostroReconciliation.Severity.AGEING, unmatched.get(1).severity());
            assertEquals(NostroReconciliation.Severity.STALE, unmatched.get(2).severity());
            assertEquals(2, account.ageing().size());
            assertEquals(1, account.stale().size());
        }

        @Test
        @DisplayName("items are matched by reference, not by amount and date")
        void matchedByReference() {
            // Matching by amount and date produces false matches between two payments of the same
            // round figure on the same day, and those are common.
            NostroReconciliation account = new NostroReconciliation(
                    "CHASUS33", usd("1000000.00"), usd("1000000.00"), TODAY)
                    .ours(new NostroReconciliation.Item("PMT-A", usd("5000.00"), TODAY, false))
                    .theirs(new NostroReconciliation.Item("PMT-B", usd("5000.00"), TODAY, false));

            assertEquals(2, account.unmatched().size(),
                    "same amount, same day, different payments");
        }

        @Test
        @DisplayName("a matched item leaves nothing outstanding")
        void matchedItemsDrop() {
            NostroReconciliation account = new NostroReconciliation(
                    "CHASUS33", usd("1000000.00"), usd("1000000.00"), TODAY)
                    .ours(new NostroReconciliation.Item("PMT-A", usd("5000.00"), TODAY, false))
                    .theirs(new NostroReconciliation.Item("PMT-A", usd("5000.00"), TODAY, false));

            assertTrue(account.unmatched().isEmpty());
            assertTrue(account.isReconciled());
        }

        @Test
        @DisplayName("the two sides of a nostro are the same currency")
        void currencyMustMatch() {
            assertThrows(IllegalArgumentException.class, () -> new NostroReconciliation(
                    "CHASUS33", usd("1000.00"), brl("1000.00"), TODAY));
        }
    }
}
