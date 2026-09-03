package com.numeraire.regulatory;

import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Operational risk capital under the standardised measurement approach.
 *
 * <p>Operational risk is the losses that come from the bank operating rather than from lending or
 * trading: fraud, a failed settlement, a mis-sold product, a fine. It is the category that produced
 * the largest single losses in banking history -- Barings, Société Générale, the payment protection
 * insurance provisions -- and it is the hardest to capitalise, because there is no exposure to
 * measure. A bank does not choose how much operational risk to take.
 *
 * <p>Basel's answer after 2017 is deliberately blunt: <b>size is the proxy for risk</b>. The
 * business indicator is built from income and expense rather than from anything risk-sensitive,
 * because the internal models banks used before produced numbers that fell whenever a bank wanted
 * them to. The marginal coefficient rises in buckets -- 12 percent, 15 percent, 18 percent -- so a
 * larger bank holds proportionally more.
 *
 * <p>The loss multiplier is the one risk-sensitive part, and it works in a way worth stating: it
 * scales capital by the bank's own loss history over ten years. A bank that has lost heavily holds
 * more; one that has not holds less, floored at the point where the multiplier stops helping. The
 * floor exists because a bank with no loss history is not necessarily safe -- it may simply be new,
 * or not recording.
 */
public record OperationalRisk(
        Money interestComponent,
        Money servicesComponent,
        Money financialComponent,
        List<Money> annualLosses) {

    private static final MathContext PRECISION = new MathContext(16, RoundingMode.HALF_EVEN);

    /** The bucket boundaries, in the reporting currency. */
    public static final long BUCKET_1_CEILING = 1_000_000_000_00L;
    public static final long BUCKET_2_CEILING = 30_000_000_000_00L;

    /** The marginal coefficients. */
    public static final BigDecimal COEFFICIENT_1 = new BigDecimal("0.12");
    public static final BigDecimal COEFFICIENT_2 = new BigDecimal("0.15");
    public static final BigDecimal COEFFICIENT_3 = new BigDecimal("0.18");

    /** The multiplier applied to average annual losses. */
    public static final BigDecimal LOSS_MULTIPLIER = BigDecimal.valueOf(15);

    public OperationalRisk {
        Objects.requireNonNull(interestComponent, "interestComponent");
        Objects.requireNonNull(servicesComponent, "servicesComponent");
        Objects.requireNonNull(financialComponent, "financialComponent");
        annualLosses = List.copyOf(annualLosses == null ? List.of() : annualLosses);
    }

    /**
     * The business indicator: the bank's size, measured through its income statement.
     *
     * <p>Not risk-sensitive, on purpose. The internal models banks used before 2017 produced
     * numbers that fell whenever a bank wanted them to.
     */
    public Money businessIndicator() {
        return interestComponent.plus(servicesComponent).plus(financialComponent);
    }

    /**
     * The business indicator component: the indicator through the marginal buckets.
     *
     * <p>Marginal, not a single rate on the whole. A bank just over the first threshold pays the
     * higher rate only on the excess -- applying the higher rate to everything would make crossing
     * a boundary a cliff, and banks would manage to the boundary rather than to the risk.
     */
    public Money businessIndicatorComponent() {
        long indicator = businessIndicator().minorUnits();
        long remaining = indicator;
        long capital = 0;

        long firstBand = Math.min(remaining, BUCKET_1_CEILING);
        capital += applyRate(firstBand, COEFFICIENT_1);
        remaining -= firstBand;

        if (remaining > 0) {
            long secondBand = Math.min(remaining, BUCKET_2_CEILING - BUCKET_1_CEILING);
            capital += applyRate(secondBand, COEFFICIENT_2);
            remaining -= secondBand;
        }
        if (remaining > 0) {
            capital += applyRate(remaining, COEFFICIENT_3);
        }
        return Money.ofMinor(capital, businessIndicator().currency());
    }

    private static long applyRate(long amount, BigDecimal rate) {
        return BigDecimal.valueOf(amount).multiply(rate, PRECISION)
                .setScale(0, RoundingMode.CEILING).longValueExact();
    }

    /** The average annual operational loss over the observation period. */
    public Money averageAnnualLoss() {
        if (annualLosses.isEmpty()) {
            return Money.zero(businessIndicator().currency());
        }
        long total = 0;
        for (Money loss : annualLosses) {
            total += loss.minorUnits();
        }
        return Money.ofMinor(total / annualLosses.size(), businessIndicator().currency());
    }

    /** The loss component: fifteen times the average annual loss. */
    public Money lossComponent() {
        return averageAnnualLoss().times(LOSS_MULTIPLIER, RoundingMode.CEILING);
    }

    /**
     * The internal loss multiplier, floored at one.
     *
     * <p>A bank with a light loss history is not given credit below one. The floor exists because
     * no loss history is not the same as no risk -- the bank may simply be new, or not recording
     * what it should.
     */
    public BigDecimal internalLossMultiplier() {
        Money component = businessIndicatorComponent();
        if (component.isZero()) {
            return BigDecimal.ONE;
        }
        BigDecimal ratio = BigDecimal.valueOf(lossComponent().minorUnits())
                .divide(BigDecimal.valueOf(component.minorUnits()), PRECISION);

        // ln(e - 1 + ratio), the standard's own shape: it grows with the ratio and flattens.
        double multiplier = Math.log(Math.E - 1 + ratio.doubleValue());
        return multiplier < 1.0
                ? BigDecimal.ONE
                : BigDecimal.valueOf(multiplier).round(PRECISION);
    }

    /** The capital requirement. */
    public Money requiredCapital() {
        return businessIndicatorComponent()
                .times(internalLossMultiplier(), RoundingMode.CEILING);
    }

    /**
     * The risk-weighted asset equivalent, for the capital ratio.
     *
     * <p>Multiplied by 12.5, which is the reciprocal of the 8 percent minimum. Operational risk is
     * expressed as capital and the ratio wants risk-weighted assets, so the conversion is
     * mechanical and always in that direction.
     */
    public Money riskWeightedAssets() {
        return requiredCapital().times(BigDecimal.valueOf(12.5), RoundingMode.CEILING);
    }

    @Override
    public String toString() {
        return "OperationalRisk[BI " + businessIndicator() + ", BIC "
                + businessIndicatorComponent() + ", ILM "
                + internalLossMultiplier().setScale(4, RoundingMode.HALF_EVEN)
                + ", capital " + requiredCapital() + "]";
    }
}
