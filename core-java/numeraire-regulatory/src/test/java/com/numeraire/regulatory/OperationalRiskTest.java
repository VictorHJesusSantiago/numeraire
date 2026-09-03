package com.numeraire.regulatory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OperationalRiskTest {

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static OperationalRisk small() {
        return new OperationalRisk(
                brl("400000000.00"), brl("300000000.00"), brl("100000000.00"), List.of());
    }

    @Test
    @DisplayName("the business indicator is size, measured through the income statement")
    void indicatorIsSize() {
        // Not risk-sensitive, on purpose. The internal models banks used before 2017 produced
        // numbers that fell whenever a bank wanted them to.
        assertEquals(brl("800000000.00"), small().businessIndicator());
    }

    @Test
    @DisplayName("the coefficients are marginal, so crossing a boundary is not a cliff")
    void coefficientsAreMarginal() {
        // Applying the higher rate to the whole indicator would make banks manage to the boundary
        // rather than to the risk.
        OperationalRisk justUnder = new OperationalRisk(
                brl("1000000000.00"), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL),
                List.of());
        OperationalRisk justOver = new OperationalRisk(
                brl("1000000100.00"), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL),
                List.of());

        // 12 percent of the first billion.
        assertEquals(brl("120000000.00"), justUnder.businessIndicatorComponent());
        // And 15 percent of the hundred above it: 120,000,000 + 15.
        assertEquals(brl("120000015.00"), justOver.businessIndicatorComponent());
    }

    @Test
    @DisplayName("the third bucket applies only above thirty billion")
    void thirdBucket() {
        OperationalRisk large = new OperationalRisk(
                brl("40000000000.00"), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL),
                List.of());

        // 12% of 1bn + 15% of 29bn + 18% of 10bn = 120m + 4,350m + 1,800m.
        assertEquals(brl("6270000000.00"), large.businessIndicatorComponent());
    }

    @Test
    @DisplayName("a bank with no loss history gets no credit below one")
    void multiplierIsFloored() {
        // No loss history is not the same as no risk: the bank may be new, or not recording.
        assertEquals(0, small().internalLossMultiplier().compareTo(BigDecimal.ONE));
        assertEquals(small().businessIndicatorComponent(), small().requiredCapital());
    }

    @Test
    @DisplayName("a heavy loss history raises the requirement")
    void lossesRaiseCapital() {
        OperationalRisk lossy = new OperationalRisk(
                brl("400000000.00"), brl("300000000.00"), brl("100000000.00"),
                List.of(brl("40000000.00"), brl("60000000.00"), brl("50000000.00")));

        assertEquals(brl("50000000.00"), lossy.averageAnnualLoss());
        assertEquals(brl("750000000.00"), lossy.lossComponent(), "fifteen times the average");
        assertTrue(lossy.internalLossMultiplier().compareTo(BigDecimal.ONE) > 0);
        assertTrue(lossy.requiredCapital().isGreaterThan(small().requiredCapital()));
    }

    @Test
    @DisplayName("the multiplier flattens rather than growing without bound")
    void multiplierFlattens() {
        // The standard's own shape. A bank with catastrophic losses does not face an unbounded
        // requirement, because at some point the capital charge stops being the binding control.
        OperationalRisk heavy = new OperationalRisk(
                brl("400000000.00"), brl("300000000.00"), brl("100000000.00"),
                List.of(brl("500000000.00")));
        OperationalRisk heavier = new OperationalRisk(
                brl("400000000.00"), brl("300000000.00"), brl("100000000.00"),
                List.of(brl("5000000000.00")));

        BigDecimal first = heavy.internalLossMultiplier();
        BigDecimal second = heavier.internalLossMultiplier();

        assertTrue(second.compareTo(first) > 0, "ten times the losses raises it");
        assertTrue(second.compareTo(first.multiply(BigDecimal.valueOf(2))) < 0,
                "but not tenfold: " + first + " to " + second);
    }

    @Test
    @DisplayName("capital converts to risk-weighted assets at 12.5, the reciprocal of 8 percent")
    void conversionToRwa() {
        // Operational risk is expressed as capital and the ratio wants risk-weighted assets, so
        // the conversion is mechanical and always in that direction.
        assertEquals(small().requiredCapital().times(BigDecimal.valueOf(12.5),
                java.math.RoundingMode.CEILING), small().riskWeightedAssets());
    }

    @Test
    @DisplayName("it feeds the capital ratio like any other risk-weighted asset")
    void feedsTheCapitalRatio() {
        OperationalRisk operational = small();

        CapitalAdequacy bank = new CapitalAdequacy(
                brl("100000000.00"), brl("20000000.00"), brl("30000000.00"),
                brl("1000000000.00").plus(operational.riskWeightedAssets()),
                brl("2000000000.00"));

        assertTrue(bank.cet1Ratio().compareTo(new BigDecimal("0.10")) < 0,
                "adding operational risk dilutes the ratio");
        assertTrue(bank.meetsCet1Minimum());
    }

    @Test
    @DisplayName("a bank with no business indicator has no requirement")
    void emptyBank() {
        OperationalRisk none = new OperationalRisk(
                Money.zero(Currencies.BRL), Money.zero(Currencies.BRL),
                Money.zero(Currencies.BRL), List.of());

        assertTrue(none.businessIndicatorComponent().isZero());
        assertEquals(0, none.internalLossMultiplier().compareTo(BigDecimal.ONE));
    }
}
