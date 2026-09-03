package com.numeraire.regulatory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StableFundingTest {

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static StableFunding in() {
        return new StableFunding(Currencies.BRL);
    }

    @Test
    @DisplayName("a retail-funded mortgage lender passes comfortably")
    void aStableBank() {
        StableFunding bank = in()
                .funding("capital", StableFunding.FundingCategory.CAPITAL, brl("100000000.00"))
                .funding("depositos varejo", StableFunding.FundingCategory.RETAIL_STABLE,
                        brl("900000000.00"))
                .asset("caixa", StableFunding.AssetCategory.CASH, brl("50000000.00"))
                .asset("titulos publicos", StableFunding.AssetCategory.LEVEL_1,
                        brl("150000000.00"))
                .asset("financiamento imobiliario", StableFunding.AssetCategory.MORTGAGE,
                        brl("800000000.00"));

        // 100m + 855m available; 0 + 7.5m + 520m required.
        assertEquals(brl("955000000.00"), bank.availableStableFunding());
        assertEquals(brl("527500000.00"), bank.requiredStableFunding());
        assertTrue(bank.meetsMinimum());
        assertTrue(bank.shortfall().isZero());
    }

    @Test
    @DisplayName("a liquid buffer funded overnight passes the LCR and fails this")
    void theRatioTheLcrCannotSee() {
        // Precisely the position that killed the institutions of 2008: a large liquid buffer
        // funded entirely short. A thirty-day test cannot see it.
        StableFunding bank = in()
                .funding("interbancario overnight",
                        StableFunding.FundingCategory.FINANCIAL_SHORT, brl("900000000.00"))
                .funding("capital", StableFunding.FundingCategory.CAPITAL, brl("50000000.00"))
                .asset("titulos publicos", StableFunding.AssetCategory.LEVEL_1,
                        brl("500000000.00"))
                .asset("credito corporativo", StableFunding.AssetCategory.CORPORATE_LOAN_LONG,
                        brl("450000000.00"));

        assertEquals(brl("50000000.00"), bank.availableStableFunding(),
                "overnight financial funding counts for nothing");
        assertFalse(bank.meetsMinimum());
        assertTrue(bank.shortfall().isPositive());
    }

    @Test
    @DisplayName("encumbering a liquid asset makes it require full stable funding")
    void encumbranceIsThePenalty() {
        // Pledging government bonds for repo converts a five-percent asset into a hundred-percent
        // one, and the repo raised counts for little on the other side. It fails twice over.
        StableFunding unpledged = in()
                .funding("capital", StableFunding.FundingCategory.CAPITAL, brl("100000000.00"))
                .asset("titulos publicos", StableFunding.AssetCategory.LEVEL_1,
                        brl("500000000.00"));

        StableFunding pledged = in()
                .funding("capital", StableFunding.FundingCategory.CAPITAL, brl("100000000.00"))
                .encumbered("titulos dados em garantia", StableFunding.AssetCategory.LEVEL_1,
                        brl("500000000.00"));

        assertEquals(brl("25000000.00"), unpledged.requiredStableFunding());
        assertEquals(brl("500000000.00"), pledged.requiredStableFunding());
        assertEquals(brl("475000000.00"), pledged.encumbrancePenalty());

        assertTrue(unpledged.meetsMinimum());
        assertFalse(pledged.meetsMinimum());
        assertTrue(pledged.findings().stream()
                .anyMatch(finding -> finding.contains("cannot be sold")),
                pledged.findings().toString());
    }

    @Test
    @DisplayName("funding weights fall with how likely the money is to leave")
    void fundingWeights() {
        assertEquals(0, StableFunding.FundingCategory.CAPITAL.factor()
                .compareTo(BigDecimal.ONE));
        assertEquals(0, StableFunding.FundingCategory.RETAIL_STABLE.factor()
                .compareTo(new BigDecimal("0.95")));
        assertEquals(0, StableFunding.FundingCategory.FINANCIAL_SHORT.factor()
                .compareTo(BigDecimal.ZERO));

        assertTrue(StableFunding.FundingCategory.RETAIL_STABLE.factor()
                .compareTo(StableFunding.FundingCategory.WHOLESALE_UNDER_YEAR.factor()) > 0);
    }

    @Test
    @DisplayName("asset weights rise with how long the money is tied up")
    void assetWeights() {
        assertEquals(0, StableFunding.AssetCategory.CASH.factor().compareTo(BigDecimal.ZERO));
        assertEquals(0, StableFunding.AssetCategory.MORTGAGE.factor()
                .compareTo(new BigDecimal("0.65")));
        assertEquals(0, StableFunding.AssetCategory.OTHER.factor().compareTo(BigDecimal.ONE));

        assertTrue(StableFunding.AssetCategory.CORPORATE_LOAN_LONG.factor()
                .compareTo(StableFunding.AssetCategory.RETAIL_LOAN_SHORT.factor()) > 0);
    }

    @Test
    @DisplayName("a bank with no assets reports zero rather than infinity")
    void handlesAnEmptyBalanceSheet() {
        StableFunding shell = in()
                .funding("capital", StableFunding.FundingCategory.CAPITAL, brl("1000000.00"));

        assertEquals(0, shell.ratio().compareTo(BigDecimal.ZERO));
        assertFalse(shell.meetsMinimum());
    }

    @Test
    @DisplayName("the two liquidity ratios answer different questions")
    void nsfrAndLcrAreNotTheSameTest() {
        // A bank can pass the thirty-day test and fail the one-year one, which is the whole reason
        // both exist.
        LiquidityCoverage thirtyDays = LiquidityCoverage.inReais()
                .asset("titulos publicos", HqlaLevel.LEVEL_1, brl("500000000.00"))
                .outflow("interbancario", OutflowCategory.FINANCIAL_INSTITUTION,
                        brl("400000000.00"))
                .build();

        StableFunding oneYear = in()
                .funding("interbancario overnight",
                        StableFunding.FundingCategory.FINANCIAL_SHORT, brl("400000000.00"))
                .asset("credito corporativo", StableFunding.AssetCategory.CORPORATE_LOAN_LONG,
                        brl("450000000.00"));

        assertTrue(thirtyDays.meetsMinimum(), "the buffer covers thirty days");
        assertFalse(oneYear.meetsMinimum(), "and the funding structure is not sustainable");
    }

    @Test
    @DisplayName("a weight outside zero to one is refused")
    void weightsAreFractions() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new StableFunding.Item("x", brl("1.00"), new BigDecimal("1.5"), false));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new StableFunding.Item("x", brl("1.00"), new BigDecimal("-0.1"), false));
    }
}
