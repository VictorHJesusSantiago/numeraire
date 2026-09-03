package com.numeraire.regulatory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class LiquidityTest {

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    @Nested
    class TheBuffer {

        @Test
        @DisplayName("each level counts at what it would fetch in a stress, not at market")
        void haircutsApply() {
            // The two diverge most for exactly the assets a bank would rather count in full.
            assertEquals(0, HqlaLevel.LEVEL_1.haircut().compareTo(BigDecimal.ZERO));
            assertEquals(0, HqlaLevel.LEVEL_2A.haircut().compareTo(new BigDecimal("0.15")));
            assertEquals(0, HqlaLevel.LEVEL_2B.haircut().compareTo(new BigDecimal("0.50")));

            LiquidityCoverage.LiquidAsset equity = new LiquidityCoverage.LiquidAsset(
                    "acoes", HqlaLevel.LEVEL_2B, brl("1000000.00"));
            assertEquals(brl("500000.00"), equity.afterHaircut());
        }

        @Test
        @DisplayName("level 2 is capped at 40 percent of the stock, so the buffer cannot be bonds")
        void levelTwoIsCapped() {
            // Summing the haircut assets without the caps overstates the buffer, and overstates it
            // most for the banks holding the least liquid mix.
            LiquidityCoverage coverage = LiquidityCoverage.inReais()
                    .asset("caixa", HqlaLevel.LEVEL_1, brl("60000000.00"))
                    .asset("debentures", HqlaLevel.LEVEL_2A, brl("100000000.00"))
                    .outflow("varejo", OutflowCategory.RETAIL_STABLE, brl("100000000.00"))
                    .build();

            // Level 1 is 60m. Level 2 may be at most two thirds of that -- 40m -- which is 40
            // percent of the 100m total.
            assertEquals(brl("60000000.00"), coverage.level1());
            assertEquals(brl("85000000.00"), coverage.level2aUncapped(), "after the 15% haircut");
            assertEquals(brl("100000000.00"), coverage.totalStock());
            assertEquals(brl("45000000.00"), coverage.stockExcludedByCaps());

            BigDecimal levelTwoShare = coverage.totalStock().minus(coverage.level1())
                    .ratioTo(coverage.totalStock(), 4);
            assertEquals(0, levelTwoShare.compareTo(new BigDecimal("0.4000")));
        }

        @Test
        @DisplayName("level 2B is capped tighter, inside the level 2 allowance")
        void levelTwoBIsCappedTighter() {
            LiquidityCoverage coverage = LiquidityCoverage.inReais()
                    .asset("caixa", HqlaLevel.LEVEL_1, brl("85000000.00"))
                    .asset("acoes", HqlaLevel.LEVEL_2B, brl("100000000.00"))
                    .outflow("varejo", OutflowCategory.RETAIL_STABLE, brl("100000000.00"))
                    .build();

            // Level 1 is 85m; level 2B may be at most 15 percent of the total, which is 15m.
            assertEquals(brl("50000000.00"), coverage.level2bUncapped(), "after the 50% haircut");
            assertEquals(brl("100000000.00"), coverage.totalStock());

            BigDecimal share = coverage.totalStock().minus(coverage.level1())
                    .ratioTo(coverage.totalStock(), 4);
            assertEquals(0, share.compareTo(new BigDecimal("0.1500")));
        }

        @Test
        @DisplayName("a buffer of only level 1 is not capped at all")
        void levelOneIsUncapped() {
            LiquidityCoverage coverage = LiquidityCoverage.inReais()
                    .asset("reservas no BC", HqlaLevel.LEVEL_1, brl("500000000.00"))
                    .outflow("varejo", OutflowCategory.RETAIL_STABLE, brl("100000000.00"))
                    .build();

            assertEquals(brl("500000000.00"), coverage.totalStock());
            assertEquals(Money.zero(Currencies.BRL), coverage.stockExcludedByCaps());
        }
    }

    @Nested
    class TheFlows {

        @Test
        @DisplayName("who the depositor is decides how fast the money leaves")
        void outflowRatesDifferByCounterparty() {
            // Retail queues made the news; the funding that killed Northern Rock was wholesale. A
            // bank funded by other banks is assumed to have no funding at all when it needs it.
            assertEquals(0, OutflowCategory.RETAIL_STABLE.rate()
                    .compareTo(new BigDecimal("0.05")));
            assertEquals(0, OutflowCategory.FINANCIAL_INSTITUTION.rate()
                    .compareTo(BigDecimal.ONE));

            assertTrue(OutflowCategory.FINANCIAL_INSTITUTION.runsEntirely());
            assertFalse(OutflowCategory.RETAIL_STABLE.runsEntirely());
            assertTrue(OutflowCategory.RETAIL_STABLE.isSticky());
            assertFalse(OutflowCategory.CORPORATE_NON_OPERATIONAL.isSticky());
        }

        @Test
        @DisplayName("an operational deposit is stickier than one that is merely parked")
        void operationalDepositsAreStickier() {
            // Moving it means moving the payroll and clearing it supports, which is why it runs at
            // a quarter rather than forty percent.
            assertTrue(OutflowCategory.OPERATIONAL_DEPOSIT.rate()
                    .compareTo(OutflowCategory.CORPORATE_NON_OPERATIONAL.rate()) < 0);
        }

        @Test
        @DisplayName("inflows are capped at 75 percent of outflows")
        void inflowsAreCapped() {
            // A bank cannot assume its way to a ratio by counting money it expects to receive. In a
            // real stress the inflows are exactly what stops arriving.
            LiquidityCoverage coverage = LiquidityCoverage.inReais()
                    .asset("caixa", HqlaLevel.LEVEL_1, brl("10000000.00"))
                    .outflow("financeiras", OutflowCategory.FINANCIAL_INSTITUTION,
                            brl("100000000.00"))
                    .inflow("emprestimos a receber", new BigDecimal("1.00"), brl("100000000.00"))
                    .build();

            assertEquals(brl("100000000.00"), coverage.grossOutflows());
            assertEquals(brl("100000000.00"), coverage.grossInflows());
            assertEquals(brl("75000000.00"), coverage.cappedInflows(), "the cap bites");
            assertEquals(brl("25000000.00"), coverage.netOutflows(),
                    "a quarter of the outflow must be covered by assets already held");
        }

        @Test
        @DisplayName("net outflows never go negative")
        void netOutflowsHaveAFloor() {
            // A bank expecting more than it pays out still needs a buffer.
            LiquidityCoverage coverage = LiquidityCoverage.inReais()
                    .asset("caixa", HqlaLevel.LEVEL_1, brl("1000000.00"))
                    .outflow("varejo", OutflowCategory.RETAIL_STABLE, brl("10000000.00"))
                    .inflow("a receber", new BigDecimal("1.00"), brl("500000000.00"))
                    .build();

            assertTrue(coverage.netOutflows().isPositive());
            assertEquals(brl("125000.00"), coverage.netOutflows(),
                    "500,000 of outflow less the 75% cap");
        }
    }

    @Nested
    class TheRatio {

        @Test
        @DisplayName("a bank funded by retail and holding cash passes comfortably")
        void aHealthyBank() {
            LiquidityCoverage coverage = LiquidityCoverage.inReais()
                    .asset("reservas no BC", HqlaLevel.LEVEL_1, brl("50000000.00"))
                    .asset("titulos publicos", HqlaLevel.LEVEL_1, brl("100000000.00"))
                    .asset("debentures AA", HqlaLevel.LEVEL_2A, brl("20000000.00"))
                    .outflow("deposito varejo segurado", OutflowCategory.RETAIL_STABLE,
                            brl("800000000.00"))
                    .outflow("deposito corporativo", OutflowCategory.CORPORATE_NON_OPERATIONAL,
                            brl("100000000.00"))
                    .inflow("emprestimos vincendos", new BigDecimal("0.50"), brl("40000000.00"))
                    .build();

            assertTrue(coverage.meetsMinimum(), coverage.toString());
            assertTrue(coverage.shortfall().isZero());
        }

        @Test
        @DisplayName("a bank funded by other banks fails, however much cash it holds relative to retail")
        void wholesaleFundingIsExpensive() {
            // The same balance-sheet size, funded differently. This is the comparison the ratio
            // exists to make.
            LiquidityCoverage retailFunded = LiquidityCoverage.inReais()
                    .asset("caixa", HqlaLevel.LEVEL_1, brl("50000000.00"))
                    .outflow("varejo", OutflowCategory.RETAIL_STABLE, brl("900000000.00"))
                    .build();

            LiquidityCoverage wholesaleFunded = LiquidityCoverage.inReais()
                    .asset("caixa", HqlaLevel.LEVEL_1, brl("50000000.00"))
                    .outflow("interbancario", OutflowCategory.FINANCIAL_INSTITUTION,
                            brl("900000000.00"))
                    .build();

            assertEquals(brl("45000000.00"), retailFunded.netOutflows());
            assertEquals(brl("900000000.00"), wholesaleFunded.netOutflows());

            assertTrue(retailFunded.meetsMinimum());
            assertFalse(wholesaleFunded.meetsMinimum());
            assertEquals(brl("850000000.00"), wholesaleFunded.shortfall());
        }

        @Test
        @DisplayName("the shortfall says how much more buffer would reach 100 percent")
        void reportsTheShortfall() {
            LiquidityCoverage coverage = LiquidityCoverage.inReais()
                    .asset("caixa", HqlaLevel.LEVEL_1, brl("30000000.00"))
                    .outflow("varejo", OutflowCategory.RETAIL_LESS_STABLE, brl("500000000.00"))
                    .build();

            assertEquals(brl("50000000.00"), coverage.netOutflows());
            assertEquals(brl("20000000.00"), coverage.shortfall());
            assertEquals(0, coverage.ratio().setScale(2, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("0.60")));
        }

        @Test
        @DisplayName("the findings name the caps that bit")
        void findingsExplain() {
            LiquidityCoverage coverage = LiquidityCoverage.inReais()
                    .asset("caixa", HqlaLevel.LEVEL_1, brl("10000000.00"))
                    .asset("acoes", HqlaLevel.LEVEL_2B, brl("100000000.00"))
                    .outflow("interbancario", OutflowCategory.FINANCIAL_INSTITUTION,
                            brl("100000000.00"))
                    .inflow("a receber", new BigDecimal("1.00"), brl("100000000.00"))
                    .build();

            assertTrue(coverage.findings().stream()
                    .anyMatch(finding -> finding.contains("excluded by the caps")),
                    coverage.findings().toString());
            assertTrue(coverage.findings().stream()
                    .anyMatch(finding -> finding.contains("75% cap")),
                    coverage.findings().toString());
        }

        @Test
        @DisplayName("a bank with no outflows reports zero rather than infinity")
        void handlesNoOutflows() {
            LiquidityCoverage coverage = LiquidityCoverage.inReais()
                    .asset("caixa", HqlaLevel.LEVEL_1, brl("1000000.00"))
                    .build();

            assertEquals(0, coverage.ratio().compareTo(BigDecimal.ZERO));
            assertFalse(coverage.meetsMinimum(), "a shell must not read as liquid");
        }
    }
}
