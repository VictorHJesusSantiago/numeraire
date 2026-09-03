package com.numeraire.regulatory;

import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Basel III capital adequacy: how much of a bank's own money stands behind its risks.
 *
 * <p>The three ratios are all the same fraction with a different numerator, and the ordering of the
 * numerators is the whole idea. Common equity is the only capital that absorbs losses while the
 * bank is still trading -- it can simply stop paying dividends. Additional tier 1 absorbs losses at
 * a trigger, and tier 2 absorbs them only in liquidation, which is to say after the depositors have
 * already had their fright. So the minimum for common equity is set separately and is the one that
 * actually binds.
 *
 * <p>The published minimums, which this class checks against:
 *
 * <ul>
 *   <li>common equity tier 1, 4.5 percent of risk-weighted assets
 *   <li>tier 1, 6 percent
 *   <li>total capital, 8 percent
 *   <li>a capital conservation buffer of a further 2.5 percent, in common equity
 * </ul>
 *
 * <p><b>The buffer is not a minimum and treating it as one gets the behaviour backwards.</b> A bank
 * below it is not in breach and is not closed; it is restricted from paying dividends and bonuses
 * until it rebuilds. The buffer exists to be spent in a downturn -- that is its entire purpose --
 * and a supervisor who treats a dip into it as a failure has converted a shock absorber into a
 * cliff, which is precisely what happened in 2020 when banks would not use buffers they had spent
 * a decade accumulating.
 *
 * <p>The leverage ratio is deliberately not risk-weighted. It exists because risk weights can be
 * argued down and a simple ratio cannot: a bank whose assets are all zero-weighted sovereign debt
 * has an infinite capital ratio and can still be levered fifty to one.
 */
public record CapitalAdequacy(
        Money commonEquityTier1,
        Money additionalTier1,
        Money tier2,
        Money riskWeightedAssets,
        Money totalExposure) {

    private static final MathContext PRECISION = new MathContext(12, RoundingMode.HALF_EVEN);

    /** The published minimums, as fractions of risk-weighted assets. */
    public static final BigDecimal CET1_MINIMUM = new BigDecimal("0.045");
    public static final BigDecimal TIER1_MINIMUM = new BigDecimal("0.06");
    public static final BigDecimal TOTAL_MINIMUM = new BigDecimal("0.08");
    public static final BigDecimal CONSERVATION_BUFFER = new BigDecimal("0.025");
    public static final BigDecimal LEVERAGE_MINIMUM = new BigDecimal("0.03");

    public CapitalAdequacy {
        Objects.requireNonNull(commonEquityTier1, "commonEquityTier1");
        Objects.requireNonNull(additionalTier1, "additionalTier1");
        Objects.requireNonNull(tier2, "tier2");
        Objects.requireNonNull(riskWeightedAssets, "riskWeightedAssets");
        Objects.requireNonNull(totalExposure, "totalExposure");

        if (riskWeightedAssets.isNegative() || totalExposure.isNegative()) {
            throw new IllegalArgumentException("exposures are not negative");
        }
    }

    // ------------------------------------------------------------------ capital

    /** Tier 1: the capital that absorbs losses while the bank is still a going concern. */
    public Money tier1() {
        return commonEquityTier1.plus(additionalTier1);
    }

    /** Everything that counts, including the capital that only helps in liquidation. */
    public Money totalCapital() {
        return tier1().plus(tier2);
    }

    // ------------------------------------------------------------------ ratios

    public BigDecimal cet1Ratio() {
        return ratio(commonEquityTier1);
    }

    public BigDecimal tier1Ratio() {
        return ratio(tier1());
    }

    public BigDecimal totalCapitalRatio() {
        return ratio(totalCapital());
    }

    private BigDecimal ratio(Money capital) {
        if (riskWeightedAssets.isZero()) {
            // A bank with no risk-weighted assets has an undefined ratio rather than an infinite
            // one, and reporting a large number would let a shell entity look well capitalised.
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(capital.minorUnits())
                .divide(BigDecimal.valueOf(riskWeightedAssets.minorUnits()), PRECISION);
    }

    /**
     * Tier 1 capital against total exposure, with no risk weighting at all.
     *
     * <p>Total exposure is larger than total assets: it adds the off-balance-sheet commitments and
     * derivative exposures that a balance sheet does not show. Computing this against assets alone
     * flatters the ratio, and off-balance-sheet is exactly where the leverage that matters tends to
     * sit.
     */
    public BigDecimal leverageRatio() {
        if (totalExposure.isZero()) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(tier1().minorUnits())
                .divide(BigDecimal.valueOf(totalExposure.minorUnits()), PRECISION);
    }

    // ------------------------------------------------------------------ the verdict

    public boolean meetsCet1Minimum() {
        return cet1Ratio().compareTo(CET1_MINIMUM) >= 0;
    }

    public boolean meetsTier1Minimum() {
        return tier1Ratio().compareTo(TIER1_MINIMUM) >= 0;
    }

    public boolean meetsTotalMinimum() {
        return totalCapitalRatio().compareTo(TOTAL_MINIMUM) >= 0;
    }

    public boolean meetsLeverageMinimum() {
        return leverageRatio().compareTo(LEVERAGE_MINIMUM) >= 0;
    }

    /** Every published minimum is met. Below any of these the bank is in breach. */
    public boolean meetsAllMinimums() {
        return meetsCet1Minimum() && meetsTier1Minimum()
                && meetsTotalMinimum() && meetsLeverageMinimum();
    }

    /** Whether the conservation buffer is intact on top of the common equity minimum. */
    public boolean bufferIntact() {
        return cet1Ratio().compareTo(CET1_MINIMUM.add(CONSERVATION_BUFFER)) >= 0;
    }

    /**
     * How much of profit may be distributed, given where the buffer stands.
     *
     * <p>The framework restricts distributions in quartiles as the buffer erodes: fully within it,
     * everything may be paid; in the top quartile of the shortfall, forty percent; then sixty,
     * eighty, and at the bottom nothing. This is the actual consequence of dipping into a buffer --
     * not a breach, but a bank that cannot pay a dividend or a bonus until it rebuilds.
     */
    public BigDecimal maximumDistributableFraction() {
        if (!meetsCet1Minimum()) {
            return BigDecimal.ZERO;
        }
        BigDecimal excess = cet1Ratio().subtract(CET1_MINIMUM);
        if (excess.compareTo(CONSERVATION_BUFFER) >= 0) {
            return BigDecimal.ONE;
        }

        BigDecimal quartile = CONSERVATION_BUFFER.divide(BigDecimal.valueOf(4), PRECISION);
        if (excess.compareTo(quartile.multiply(BigDecimal.valueOf(3))) >= 0) {
            return new BigDecimal("0.60");
        }
        if (excess.compareTo(quartile.multiply(BigDecimal.valueOf(2))) >= 0) {
            return new BigDecimal("0.40");
        }
        if (excess.compareTo(quartile) >= 0) {
            return new BigDecimal("0.20");
        }
        return BigDecimal.ZERO;
    }

    /** How much more common equity would restore the buffer. Zero when it is intact. */
    public Money commonEquityShortfall() {
        BigDecimal required = CET1_MINIMUM.add(CONSERVATION_BUFFER);
        Money needed = riskWeightedAssets.times(required, RoundingMode.CEILING);
        return needed.isGreaterThan(commonEquityTier1)
                ? needed.minus(commonEquityTier1)
                : Money.zero(commonEquityTier1.currency());
    }

    /** Every finding, in the words a supervisory report uses. */
    public List<String> findings() {
        List<String> findings = new ArrayList<>();
        if (!meetsCet1Minimum()) {
            findings.add("common equity tier 1 is " + percent(cet1Ratio())
                    + " against a minimum of 4.5%: a breach");
        }
        if (!meetsTier1Minimum()) {
            findings.add("tier 1 is " + percent(tier1Ratio())
                    + " against a minimum of 6%: a breach");
        }
        if (!meetsTotalMinimum()) {
            findings.add("total capital is " + percent(totalCapitalRatio())
                    + " against a minimum of 8%: a breach");
        }
        if (!meetsLeverageMinimum()) {
            findings.add("the leverage ratio is " + percent(leverageRatio())
                    + " against a minimum of 3%: a breach");
        }
        if (meetsCet1Minimum() && !bufferIntact()) {
            findings.add("the conservation buffer is eroded: distributions are limited to "
                    + percent(maximumDistributableFraction()) + " of profit."
                    + " This is not a breach -- the buffer exists to be spent in a downturn");
        }
        return findings;
    }

    private static String percent(BigDecimal fraction) {
        return fraction.multiply(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_EVEN).toPlainString() + "%";
    }

    /** Builds the figures from a portfolio of exposures. */
    public static Money riskWeightedAssetsOf(List<RiskWeightedExposure> exposures,
            CurrencyUnit currency) {
        Money total = Money.zero(currency);
        for (RiskWeightedExposure exposure : exposures) {
            total = total.plus(exposure.riskWeightedAmount());
        }
        return total;
    }

    @Override
    public String toString() {
        return String.format("CET1 %s, tier 1 %s, total %s, leverage %s%s",
                percent(cet1Ratio()), percent(tier1Ratio()),
                percent(totalCapitalRatio()), percent(leverageRatio()),
                meetsAllMinimums() ? "" : " -- IN BREACH");
    }
}
