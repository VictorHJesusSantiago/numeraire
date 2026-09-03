package com.numeraire.regulatory;

import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Market risk capital under the sensitivities-based standardised approach.
 *
 * <p>Market risk is the trading book losing money because prices moved. Unlike credit risk it has a
 * measurable exposure and a measurable volatility, which is why the standardised approach can be
 * genuinely risk-sensitive rather than a size proxy.
 *
 * <p><b>The aggregation is not a sum, and assuming it is overstates capital badly.</b> A bank long
 * dollars and long euros is not twice as exposed as one long dollars alone: the two move together
 * but not identically, and the charge is
 * {@code sqrt(sum of squares + 2 * correlation * cross terms)}. Adding the charges instead assumes
 * every risk factor moves against the bank simultaneously and perfectly, which has never happened
 * and would make hedging pointless -- a bank long dollars and short dollars would be charged for
 * both.
 *
 * <p>That is the whole reason the framework is written this way. A capital rule that ignores
 * diversification punishes the bank that spreads its risk and rewards the one that concentrates,
 * which is precisely backwards.
 *
 * <p>The correlations are prescribed rather than estimated. A bank estimating its own would produce
 * high correlations in calm markets and be undercapitalised when they converge in a crisis --
 * which is what happened to the models that preceded this.
 */
public final class MarketRisk {

    private final CurrencyUnit currency;
    private final Map<RiskClass, List<Sensitivity>> sensitivities = new EnumMap<>(RiskClass.class);

    /** The classes of risk a trading book runs. */
    public enum RiskClass {
        /** Interest rate risk in the trading book. */
        INTEREST_RATE("0.017"),
        /** Credit spread risk on bonds held to trade. */
        CREDIT_SPREAD("0.030"),
        /** Equity price risk. */
        EQUITY("0.550"),
        /** Foreign exchange risk. */
        FX("0.150"),
        /** Commodity price risk. */
        COMMODITY("0.300");

        private final BigDecimal riskWeight;

        RiskClass(String riskWeight) {
            this.riskWeight = new BigDecimal(riskWeight);
        }

        /** The weight applied to a sensitivity in this class. */
        public BigDecimal riskWeight() {
            return riskWeight;
        }
    }

    /**
     * The correlation assumed between two risk classes.
     *
     * <p>Prescribed, not estimated. A bank estimating its own would produce high correlations in
     * calm markets and be undercapitalised when they converge in a crisis, which is what happened
     * to the models that preceded this.
     */
    public static BigDecimal correlation(RiskClass left, RiskClass right) {
        if (left == right) {
            return BigDecimal.ONE;
        }
        // Equities and credit spreads move together in a sell-off; rates move against both.
        if ((left == RiskClass.EQUITY && right == RiskClass.CREDIT_SPREAD)
                || (left == RiskClass.CREDIT_SPREAD && right == RiskClass.EQUITY)) {
            return new BigDecimal("0.50");
        }
        return new BigDecimal("0.25");
    }

    /** One position's sensitivity to a risk factor. */
    public record Sensitivity(String description, RiskClass riskClass, Money delta) {

        public Sensitivity {
            Objects.requireNonNull(riskClass, "riskClass");
            Objects.requireNonNull(delta, "delta");
        }

        /** The weighted sensitivity: the position times the class's risk weight. */
        public Money weighted() {
            return delta.times(riskClass.riskWeight(), RoundingMode.HALF_UP);
        }
    }

    public MarketRisk(CurrencyUnit currency) {
        this.currency = Objects.requireNonNull(currency, "currency");
        for (RiskClass riskClass : RiskClass.values()) {
            sensitivities.put(riskClass, new ArrayList<>());
        }
    }

    /**
     * Adds a position.
     *
     * <p>The delta is signed: a long position is positive and a short one negative, and that is
     * what makes hedging reduce the charge rather than increase it.
     */
    public MarketRisk position(String description, RiskClass riskClass, Money delta) {
        sensitivities.get(riskClass).add(new Sensitivity(description, riskClass, delta));
        return this;
    }

    /**
     * The net weighted sensitivity within a class.
     *
     * <p>Netted, so a long and a short in the same class offset. A framework that summed absolute
     * values would charge a perfectly hedged book as though it were unhedged.
     */
    public Money netSensitivity(RiskClass riskClass) {
        Money total = Money.zero(currency);
        for (Sensitivity sensitivity : sensitivities.get(riskClass)) {
            total = total.plus(sensitivity.weighted());
        }
        return total;
    }

    /** The charge for one class, before it is aggregated with the others. */
    public Money classCharge(RiskClass riskClass) {
        Money net = netSensitivity(riskClass);
        return net.isNegative() ? net.negated() : net;
    }

    /**
     * The total capital charge, aggregated across classes with the prescribed correlations.
     *
     * <p>{@code sqrt(sum of Ki^2 + sum over pairs of 2 * rho * Ki * Kj)}. Adding the class charges
     * instead assumes every risk factor moves against the bank simultaneously and perfectly, which
     * has never happened.
     */
    public Money requiredCapital() {
        RiskClass[] classes = RiskClass.values();
        double total = 0;

        for (RiskClass riskClass : classes) {
            double charge = classCharge(riskClass).minorUnits();
            total += charge * charge;
        }
        for (int i = 0; i < classes.length; i++) {
            for (int j = i + 1; j < classes.length; j++) {
                double left = signedCharge(classes[i]);
                double right = signedCharge(classes[j]);
                total += 2 * correlation(classes[i], classes[j]).doubleValue() * left * right;
            }
        }

        // The floor is zero: a set of offsetting positions cannot produce a negative requirement,
        // however the cross terms come out.
        double capital = total <= 0 ? 0 : Math.sqrt(total);
        return Money.ofMinor(Math.round(capital), currency);
    }

    /** The signed net charge, which is what lets an offsetting pair reduce the cross term. */
    private double signedCharge(RiskClass riskClass) {
        return netSensitivity(riskClass).minorUnits();
    }

    /**
     * What the charge would be if the classes were simply added.
     *
     * <p>For comparison. The gap between this and the real charge is what diversification is worth,
     * and it is the number a risk committee actually argues about.
     */
    public Money undiversifiedCapital() {
        Money total = Money.zero(currency);
        for (RiskClass riskClass : RiskClass.values()) {
            total = total.plus(classCharge(riskClass));
        }
        return total;
    }

    /** How much the correlations save against a straight sum. */
    public Money diversificationBenefit() {
        Money undiversified = undiversifiedCapital();
        Money required = requiredCapital();
        return undiversified.isGreaterThan(required)
                ? undiversified.minus(required)
                : Money.zero(currency);
    }

    /** The risk-weighted asset equivalent, at the same 12.5 multiplier. */
    public Money riskWeightedAssets() {
        return requiredCapital().times(BigDecimal.valueOf(12.5), RoundingMode.CEILING);
    }

    public List<Sensitivity> positionsIn(RiskClass riskClass) {
        return List.copyOf(sensitivities.get(riskClass));
    }

    @Override
    public String toString() {
        return "MarketRisk[capital " + requiredCapital() + ", undiversified "
                + undiversifiedCapital() + ", benefit " + diversificationBenefit() + "]";
    }
}
