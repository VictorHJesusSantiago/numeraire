package com.numeraire.regulatory;

import com.numeraire.common.money.Money;
import java.util.Objects;

/**
 * One exposure and the bucket it falls in.
 *
 * <p>The credit conversion factor is here because an undrawn commitment is not a zero exposure. A
 * bank that has promised a company a hundred million and lent it nothing still carries risk: the
 * company will draw it precisely when it is in trouble, which is the moment the bank would rather
 * it did not. So the commitment is converted to an on-balance-sheet equivalent before it is
 * weighted, and the factor rises with how hard the commitment is to cancel.
 */
public record RiskWeightedExposure(
        String reference,
        Money exposure,
        RiskWeight weight,
        java.math.BigDecimal creditConversionFactor) {

    public RiskWeightedExposure {
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(exposure, "exposure");
        Objects.requireNonNull(weight, "weight");
        Objects.requireNonNull(creditConversionFactor, "creditConversionFactor");
        if (exposure.isNegative()) {
            throw new IllegalArgumentException("an exposure is not negative: " + exposure);
        }
    }

    /** A drawn exposure: fully on the balance sheet. */
    public static RiskWeightedExposure drawn(String reference, Money exposure, RiskWeight weight) {
        return new RiskWeightedExposure(reference, exposure, weight, java.math.BigDecimal.ONE);
    }

    /** A commitment the bank can cancel at any time, without notice. */
    public static RiskWeightedExposure unconditionallyCancellable(
            String reference, Money commitment, RiskWeight weight) {
        return new RiskWeightedExposure(reference, commitment, weight,
                new java.math.BigDecimal("0.10"));
    }

    /** A committed facility under a year. */
    public static RiskWeightedExposure shortCommitment(
            String reference, Money commitment, RiskWeight weight) {
        return new RiskWeightedExposure(reference, commitment, weight,
                new java.math.BigDecimal("0.20"));
    }

    /** A committed facility over a year: half of it counts. */
    public static RiskWeightedExposure longCommitment(
            String reference, Money commitment, RiskWeight weight) {
        return new RiskWeightedExposure(reference, commitment, weight,
                new java.math.BigDecimal("0.50"));
    }

    /** The on-balance-sheet equivalent, before the risk weight is applied. */
    public Money exposureAtDefault() {
        return exposure.times(creditConversionFactor, java.math.RoundingMode.HALF_UP);
    }

    /** What this exposure contributes to risk-weighted assets. */
    public Money riskWeightedAmount() {
        return weight.apply(exposureAtDefault());
    }

    @Override
    public String toString() {
        return reference + " " + exposure + " at " + weight + " -> " + riskWeightedAmount();
    }
}
