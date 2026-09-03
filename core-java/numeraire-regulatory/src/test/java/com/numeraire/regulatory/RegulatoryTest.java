package com.numeraire.regulatory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RegulatoryTest {

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    /** A bank comfortably above every minimum: CET1 of 10 percent on RWA of a billion. */
    private static CapitalAdequacy healthy() {
        return new CapitalAdequacy(
                brl("100000000.00"), brl("20000000.00"), brl("30000000.00"),
                brl("1000000000.00"), brl("2000000000.00"));
    }

    @Nested
    class RiskWeights {

        @Test
        @DisplayName("a domestic sovereign exposure consumes no capital at all")
        void sovereignIsZeroWeighted() {
            // The largest single instance of the framework shaping behaviour: a bank can hold an
            // unlimited amount of its own government's bonds without putting up a cent.
            assertTrue(RiskWeight.SOVEREIGN_DOMESTIC.isZeroWeighted());
            assertEquals(Money.zero(Currencies.BRL),
                    RiskWeight.SOVEREIGN_DOMESTIC.apply(brl("100000000.00")));

            assertFalse(RiskWeight.CORPORATE.isZeroWeighted());
            assertEquals(brl("100000000.00"), RiskWeight.CORPORATE.apply(brl("100000000.00")));
        }

        @Test
        @DisplayName("the mortgage weight depends on the loan-to-value, not on the collateral type")
        void mortgageWeightFollowsLoanToValue() {
            // A ninety-five percent mortgage is not the same risk as a fifty percent one, and
            // treating them alike is what the framework stopped doing after 2008.
            assertEquals(RiskWeight.RESIDENTIAL_MORTGAGE,
                    RiskWeight.forMortgage(new BigDecimal("0.50")));
            assertEquals(RiskWeight.RESIDENTIAL_MORTGAGE,
                    RiskWeight.forMortgage(new BigDecimal("0.80")));
            assertEquals(RiskWeight.RESIDENTIAL_MORTGAGE_HIGH_LTV,
                    RiskWeight.forMortgage(new BigDecimal("0.81")));
            assertEquals(RiskWeight.RESIDENTIAL_MORTGAGE_HIGH_LTV,
                    RiskWeight.forMortgage(new BigDecimal("0.95")));
        }

        @Test
        @DisplayName("an undrawn commitment is not a zero exposure")
        void commitmentsConvert() {
            // The company draws the facility precisely when it is in trouble, which is the moment
            // the bank would rather it did not.
            Money commitment = brl("100000000.00");

            assertEquals(brl("10000000.00"),
                    RiskWeightedExposure.unconditionallyCancellable("f1", commitment,
                            RiskWeight.CORPORATE).exposureAtDefault());
            assertEquals(brl("50000000.00"),
                    RiskWeightedExposure.longCommitment("f2", commitment,
                            RiskWeight.CORPORATE).exposureAtDefault());
            assertEquals(commitment,
                    RiskWeightedExposure.drawn("f3", commitment,
                            RiskWeight.CORPORATE).exposureAtDefault());
        }

        @Test
        @DisplayName("risk-weighted assets total the weighted exposures")
        void totalsAPortfolio() {
            List<RiskWeightedExposure> portfolio = List.of(
                    RiskWeightedExposure.drawn("tesouro", brl("500000000.00"),
                            RiskWeight.SOVEREIGN_DOMESTIC),
                    RiskWeightedExposure.drawn("corporativo", brl("200000000.00"),
                            RiskWeight.CORPORATE),
                    RiskWeightedExposure.drawn("varejo", brl("100000000.00"),
                            RiskWeight.RETAIL),
                    RiskWeightedExposure.longCommitment("limite", brl("100000000.00"),
                            RiskWeight.CORPORATE));

            // 0 + 200m + 75m + 50m = 325m against a balance sheet of 900m.
            assertEquals(brl("325000000.00"),
                    CapitalAdequacy.riskWeightedAssetsOf(portfolio, Currencies.BRL));
        }
    }

    @Nested
    class CapitalRatios {

        @Test
        @DisplayName("the three ratios are the same fraction with a different numerator")
        void computesTheRatios() {
            CapitalAdequacy bank = healthy();

            assertEquals(0, bank.cet1Ratio().setScale(4, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("0.1000")));
            assertEquals(0, bank.tier1Ratio().setScale(4, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("0.1200")));
            assertEquals(0, bank.totalCapitalRatio().setScale(4, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("0.1500")));
        }

        @Test
        @DisplayName("it checks against the published minimums")
        void checksTheMinimums() {
            assertTrue(healthy().meetsAllMinimums());
            assertTrue(healthy().findings().isEmpty());

            // CET1 of 4 percent: below the 4.5 minimum, so a breach.
            CapitalAdequacy thin = new CapitalAdequacy(
                    brl("40000000.00"), brl("20000000.00"), brl("30000000.00"),
                    brl("1000000000.00"), brl("2000000000.00"));

            assertFalse(thin.meetsCet1Minimum());
            assertTrue(thin.meetsTier1Minimum(), "tier 1 is 6 percent, exactly the minimum");
            assertFalse(thin.meetsAllMinimums());
            assertTrue(thin.findings().get(0).contains("breach"), thin.findings().toString());
        }

        @Test
        @DisplayName("the leverage ratio is not risk-weighted, and that is the point")
        void leverageIgnoresRiskWeights() {
            // A bank whose assets are all zero-weighted sovereign debt has an infinite capital
            // ratio and can still be levered fifty to one. The leverage ratio is what catches it.
            CapitalAdequacy sovereignOnly = new CapitalAdequacy(
                    brl("20000000.00"), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL),
                    brl("1000000.00"), brl("2000000000.00"));

            assertTrue(sovereignOnly.cet1Ratio().compareTo(BigDecimal.ONE) > 0,
                    "the risk-weighted ratio looks enormous");
            assertTrue(sovereignOnly.meetsCet1Minimum());
            assertFalse(sovereignOnly.meetsLeverageMinimum(),
                    "and the bank is levered a hundred to one");
            assertFalse(sovereignOnly.meetsAllMinimums());
        }

        @Test
        @DisplayName("a bank with no risk-weighted assets reports zero, not infinity")
        void handlesAnEmptyBalanceSheet() {
            CapitalAdequacy shell = new CapitalAdequacy(
                    brl("1000000.00"), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL),
                    Money.zero(Currencies.BRL), Money.zero(Currencies.BRL));

            assertEquals(0, shell.cet1Ratio().compareTo(BigDecimal.ZERO));
            assertFalse(shell.meetsAllMinimums(), "a shell must not read as well capitalised");
        }
    }

    @Nested
    class TheConservationBuffer {

        @Test
        @DisplayName("dipping into the buffer is not a breach: it restricts distributions")
        void bufferIsNotAMinimum() {
            // The buffer exists to be spent in a downturn. A supervisor treating a dip as a failure
            // has turned a shock absorber into a cliff, which is what happened in 2020.
            CapitalAdequacy dipped = new CapitalAdequacy(
                    brl("60000000.00"), brl("20000000.00"), brl("30000000.00"),
                    brl("1000000000.00"), brl("2000000000.00"));

            assertTrue(dipped.meetsCet1Minimum(), "6 percent is above the 4.5 minimum");
            assertTrue(dipped.meetsAllMinimums(), "and so it is not in breach");
            assertFalse(dipped.bufferIntact(), "but the buffer wants 7 percent");

            assertTrue(dipped.findings().get(0).contains("not a breach"),
                    dipped.findings().toString());
        }

        @Test
        @DisplayName("distributions are restricted in quartiles as the buffer erodes")
        void restrictsDistributionsByQuartile() {
            // Fully within the buffer, everything may be paid; below it, progressively less.
            assertEquals(0, healthy().maximumDistributableFraction().compareTo(BigDecimal.ONE));

            // CET1 6.5 percent: excess of 2.0 over the minimum, in the top quartile of the buffer.
            assertEquals(0, distributableAt("65000000.00").compareTo(new BigDecimal("0.60")));
            // 6.0 percent: excess of 1.5, the third quartile.
            assertEquals(0, distributableAt("60000000.00").compareTo(new BigDecimal("0.40")));
            // 5.25 percent: excess of 0.75, the second quartile.
            assertEquals(0, distributableAt("52500000.00").compareTo(new BigDecimal("0.20")));
            // 4.6 percent: barely above the minimum, nothing may be distributed.
            assertEquals(0, distributableAt("46000000.00").compareTo(BigDecimal.ZERO));
            // Below the minimum entirely.
            assertEquals(0, distributableAt("40000000.00").compareTo(BigDecimal.ZERO));
        }

        private BigDecimal distributableAt(String commonEquity) {
            return new CapitalAdequacy(
                    brl(commonEquity), brl("20000000.00"), brl("30000000.00"),
                    brl("1000000000.00"), brl("2000000000.00"))
                    .maximumDistributableFraction();
        }

        @Test
        @DisplayName("the shortfall says how much equity would restore the buffer")
        void reportsTheShortfall() {
            // The buffer wants 7 percent of a billion, which is 70 million.
            CapitalAdequacy dipped = new CapitalAdequacy(
                    brl("60000000.00"), brl("20000000.00"), brl("30000000.00"),
                    brl("1000000000.00"), brl("2000000000.00"));

            assertEquals(brl("10000000.00"), dipped.commonEquityShortfall());
            assertEquals(Money.zero(Currencies.BRL), healthy().commonEquityShortfall());
        }
    }

    @Nested
    class CreditLoss {

        private ExpectedCreditLoss mortgage(ExpectedCreditLoss.Stage stage) {
            return new ExpectedCreditLoss(
                    stage,
                    new BigDecimal("0.02"),
                    new BigDecimal("0.30"),
                    brl("300000.00"),
                    new BigDecimal("0.10"),
                    240);
        }

        @Test
        @DisplayName("a performing loan provides for twelve months and no more")
        void stageOneIsTwelveMonths() {
            ExpectedCreditLoss performing = mortgage(ExpectedCreditLoss.Stage.PERFORMING);
            assertEquals(12, ExpectedCreditLoss.Stage.PERFORMING.horizonMonths(240));

            // 2 percent over one year, times 30 percent loss, on 300,000: about 1,800 undiscounted.
            assertEquals(brl("1800.00"), performing.undiscountedLoss());
            assertTrue(performing.allowance().isLessThan(performing.undiscountedLoss()),
                    "and it is discounted");
        }

        @Test
        @DisplayName("the lifetime probability is not the annual one multiplied by the years")
        void probabilityCompoundsRatherThanMultiplying() {
            // An account can only default once. A 2 percent annual rate over twenty years is
            // 1 - 0.98^20 = 33.2 percent, not 40. The error is immaterial in year one and large
            // over a mortgage, which is exactly where the lifetime measure is used.
            ExpectedCreditLoss lifetime = mortgage(ExpectedCreditLoss.Stage.UNDERPERFORMING);
            BigDecimal probability = lifetime.horizonProbability();

            assertEquals(0, probability.setScale(3, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("0.332")), "got " + probability);
            assertTrue(probability.compareTo(new BigDecimal("0.40")) < 0,
                    "the naive multiplication would give 40 percent");
        }

        @Test
        @DisplayName("moving from stage 1 to stage 2 multiplies the provision several times over")
        void theStageTwoCliff() {
            // The central criticism of IFRS 9: provisions jump exactly when a downturn starts and
            // capital is scarcest. Worth being able to compute before the downturn.
            ExpectedCreditLoss performing = mortgage(ExpectedCreditLoss.Stage.PERFORMING);
            BigDecimal multiple = performing.stageTwoMultiple();

            assertTrue(multiple.compareTo(BigDecimal.valueOf(5)) > 0,
                    "the provision should multiply substantially, got " + multiple);
            assertTrue(performing.at(ExpectedCreditLoss.Stage.UNDERPERFORMING).allowance()
                    .isGreaterThan(performing.allowance()));
        }

        @Test
        @DisplayName("discounting matters over a lifetime horizon")
        void discountsTheLoss() {
            // A loss expected in year fifteen is worth far less today. A model that does not
            // discount overstates the provision on exactly the long assets a retail bank holds.
            ExpectedCreditLoss lifetime = mortgage(ExpectedCreditLoss.Stage.UNDERPERFORMING);

            assertTrue(lifetime.allowance().isLessThan(lifetime.undiscountedLoss()));
            BigDecimal ratio = lifetime.allowance().ratioTo(lifetime.undiscountedLoss(), 4);
            assertTrue(ratio.compareTo(new BigDecimal("0.5")) < 0,
                    "ten years of discounting at 10 percent more than halves it, got " + ratio);
        }

        @Test
        @DisplayName("an impaired loan carries a lifetime allowance too")
        void stageThreeIsLifetime() {
            assertTrue(ExpectedCreditLoss.Stage.IMPAIRED.isLifetime());
            assertTrue(ExpectedCreditLoss.Stage.UNDERPERFORMING.isLifetime());
            assertFalse(ExpectedCreditLoss.Stage.PERFORMING.isLifetime());

            assertEquals(mortgage(ExpectedCreditLoss.Stage.UNDERPERFORMING).allowance(),
                    mortgage(ExpectedCreditLoss.Stage.IMPAIRED).allowance());
        }

        @Test
        @DisplayName("the net carrying amount is what the asset is worth on the books")
        void reportsTheCarryingAmount() {
            ExpectedCreditLoss performing = mortgage(ExpectedCreditLoss.Stage.PERFORMING);
            assertEquals(brl("300000.00").minus(performing.allowance()),
                    performing.netCarryingAmount());
        }

        @Test
        @DisplayName("a horizon shorter than twelve months is not extended to twelve")
        void respectsARemainingLifeUnderAYear() {
            // A loan with three months left cannot lose money over twelve.
            ExpectedCreditLoss shortLoan = new ExpectedCreditLoss(
                    ExpectedCreditLoss.Stage.PERFORMING,
                    new BigDecimal("0.02"), new BigDecimal("0.30"),
                    brl("300000.00"), new BigDecimal("0.10"), 3);

            assertEquals(3, ExpectedCreditLoss.Stage.PERFORMING.horizonMonths(3));
            assertTrue(shortLoan.allowance().isLessThan(
                    mortgage(ExpectedCreditLoss.Stage.PERFORMING).allowance()));
        }
    }
}
