package com.numeraire.regulatory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MarketRiskTest {

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static MarketRisk book() {
        return new MarketRisk(Currencies.BRL);
    }

    @Test
    @DisplayName("a hedged position nets to nearly nothing rather than doubling")
    void hedgingReducesTheCharge() {
        // A framework that summed absolute values would charge a perfectly hedged book as though it
        // were unhedged, which would make hedging pointless.
        MarketRisk hedged = book()
                .position("comprado USD", MarketRisk.RiskClass.FX, brl("10000000.00"))
                .position("vendido USD", MarketRisk.RiskClass.FX, brl("-9500000.00"));

        assertEquals(brl("75000.00"), hedged.classCharge(MarketRisk.RiskClass.FX),
                "15 percent of the net 500,000");

        MarketRisk unhedged = book()
                .position("comprado USD", MarketRisk.RiskClass.FX, brl("10000000.00"));
        assertTrue(unhedged.classCharge(MarketRisk.RiskClass.FX)
                .isGreaterThan(hedged.classCharge(MarketRisk.RiskClass.FX)));
    }

    @Test
    @DisplayName("the aggregation is not a sum, and the difference is the diversification benefit")
    void aggregationIsNotAdditive() {
        // A bank long dollars and long equities is not as exposed as the sum: the two move together
        // but not identically. Adding assumes every factor moves against the bank simultaneously
        // and perfectly, which has never happened.
        MarketRisk diversified = book()
                .position("carteira cambial", MarketRisk.RiskClass.FX, brl("20000000.00"))
                .position("carteira de acoes", MarketRisk.RiskClass.EQUITY, brl("5000000.00"))
                .position("titulos", MarketRisk.RiskClass.INTEREST_RATE, brl("100000000.00"));

        assertTrue(diversified.requiredCapital()
                .isLessThan(diversified.undiversifiedCapital()));
        assertTrue(diversified.diversificationBenefit().isPositive());
    }

    @Test
    @DisplayName("a single-class book gets no benefit, because there is nothing to diversify with")
    void oneClassNoBenefit() {
        MarketRisk concentrated = book()
                .position("carteira cambial", MarketRisk.RiskClass.FX, brl("20000000.00"));

        assertEquals(concentrated.undiversifiedCapital(), concentrated.requiredCapital());
        assertEquals(Money.zero(Currencies.BRL), concentrated.diversificationBenefit());
    }

    @Test
    @DisplayName("each class carries its own risk weight, and equities carry the most")
    void riskWeights() {
        // An equity position is far more volatile than an interest rate one, and the weights say so
        // by a factor of thirty.
        assertEquals(0, MarketRisk.RiskClass.EQUITY.riskWeight()
                .compareTo(new BigDecimal("0.550")));
        assertEquals(0, MarketRisk.RiskClass.INTEREST_RATE.riskWeight()
                .compareTo(new BigDecimal("0.017")));

        assertTrue(MarketRisk.RiskClass.EQUITY.riskWeight()
                .compareTo(MarketRisk.RiskClass.FX.riskWeight()) > 0);
        assertTrue(MarketRisk.RiskClass.FX.riskWeight()
                .compareTo(MarketRisk.RiskClass.INTEREST_RATE.riskWeight()) > 0);
    }

    @Test
    @DisplayName("the correlations are prescribed, not estimated")
    void correlationsArePrescribed() {
        // A bank estimating its own would produce high correlations in calm markets and be
        // undercapitalised when they converge in a crisis.
        assertEquals(0, MarketRisk.correlation(
                MarketRisk.RiskClass.FX, MarketRisk.RiskClass.FX).compareTo(BigDecimal.ONE));

        // Equities and credit spreads move together in a sell-off.
        assertEquals(0, MarketRisk.correlation(
                MarketRisk.RiskClass.EQUITY, MarketRisk.RiskClass.CREDIT_SPREAD)
                .compareTo(new BigDecimal("0.50")));
        assertEquals(
                MarketRisk.correlation(MarketRisk.RiskClass.EQUITY, MarketRisk.RiskClass.CREDIT_SPREAD),
                MarketRisk.correlation(MarketRisk.RiskClass.CREDIT_SPREAD, MarketRisk.RiskClass.EQUITY),
                "the correlation is symmetric");
    }

    @Test
    @DisplayName("offsetting positions across classes reduce the charge through the cross terms")
    void oppositeSignsHelp() {
        MarketRisk sameDirection = book()
                .position("cambio", MarketRisk.RiskClass.FX, brl("10000000.00"))
                .position("acoes", MarketRisk.RiskClass.EQUITY, brl("2000000.00"));

        MarketRisk opposed = book()
                .position("cambio", MarketRisk.RiskClass.FX, brl("10000000.00"))
                .position("acoes", MarketRisk.RiskClass.EQUITY, brl("-2000000.00"));

        assertTrue(opposed.requiredCapital().isLessThan(sameDirection.requiredCapital()),
            "a short against a long reduces the requirement rather than adding to it");
    }

    @Test
    @DisplayName("an empty book requires nothing")
    void emptyBook() {
        assertEquals(Money.zero(Currencies.BRL), book().requiredCapital());
        assertEquals(Money.zero(Currencies.BRL), book().undiversifiedCapital());
    }

    @Test
    @DisplayName("the requirement is never negative however the cross terms come out")
    void neverNegative() {
        MarketRisk offsetting = book()
                .position("a", MarketRisk.RiskClass.FX, brl("1000000.00"))
                .position("b", MarketRisk.RiskClass.EQUITY, brl("-1000000.00"))
                .position("c", MarketRisk.RiskClass.COMMODITY, brl("-500000.00"));

        assertTrue(offsetting.requiredCapital().isPositiveOrZero());
    }

    @Test
    @DisplayName("it converts to risk-weighted assets like operational risk does")
    void conversionToRwa() {
        MarketRisk trading = book()
                .position("cambio", MarketRisk.RiskClass.FX, brl("20000000.00"));

        assertEquals(trading.requiredCapital().times(BigDecimal.valueOf(12.5),
                java.math.RoundingMode.CEILING), trading.riskWeightedAssets());
    }
}
