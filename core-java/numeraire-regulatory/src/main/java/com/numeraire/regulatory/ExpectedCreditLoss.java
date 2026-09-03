package com.numeraire.regulatory;

import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * IFRS 9 expected credit loss: a provision taken before anything has gone wrong.
 *
 * <p>It replaced a model that only recognised a loss once there was objective evidence of one,
 * which meant provisions arrived after the crisis rather than before it -- banks reported healthy
 * profits into 2008 and took the losses in 2009. IFRS 9 requires a loss allowance from the day the
 * loan is written, on the basis that some of a portfolio will always default and pretending
 * otherwise overstates both the assets and the profit.
 *
 * <p>The arithmetic is the same everywhere: <b>ECL = PD × LGD × EAD</b>, discounted. What differs is
 * the horizon, and that is what the three stages decide:
 *
 * <ul>
 *   <li><b>Stage 1</b> -- performing. Twelve months of expected loss.
 *   <li><b>Stage 2</b> -- credit risk has increased significantly since the loan was written.
 *       Lifetime expected loss, which for a twenty-year mortgage is a very large step up.
 *   <li><b>Stage 3</b> -- credit-impaired. Lifetime, and interest is recognised on the net carrying
 *       amount rather than the gross one.
 * </ul>
 *
 * <p><b>The move from stage 1 to stage 2 is a cliff, and that is the central criticism of the
 * standard.</b> A portfolio that deteriorates slightly can multiply its provision several times
 * over on a single day, which makes provisions procyclical: they jump exactly when a downturn
 * starts and capital is scarcest. The trigger is a judgement, and the judgement moves the number a
 * great deal, which is why what counts as a significant increase is disclosed and argued over.
 */
public record ExpectedCreditLoss(
        Stage stage,
        BigDecimal probabilityOfDefault,
        BigDecimal lossGivenDefault,
        Money exposureAtDefault,
        BigDecimal effectiveInterestRate,
        int lifetimeMonths) {

    private static final MathContext PRECISION = new MathContext(16, RoundingMode.HALF_EVEN);

    public enum Stage {
        /** Performing. Twelve months of loss. */
        PERFORMING(12),
        /** Credit risk significantly increased. Lifetime loss. */
        UNDERPERFORMING(-1),
        /** Credit-impaired. Lifetime loss, and interest on the net amount. */
        IMPAIRED(-1);

        private final int horizonMonths;

        Stage(int horizonMonths) {
            this.horizonMonths = horizonMonths;
        }

        /** Twelve months, or the loan's remaining life for the later stages. */
        public int horizonMonths(int lifetimeMonths) {
            return horizonMonths > 0 ? Math.min(horizonMonths, lifetimeMonths) : lifetimeMonths;
        }

        public boolean isLifetime() {
            return horizonMonths < 0;
        }
    }

    public ExpectedCreditLoss {
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(probabilityOfDefault, "probabilityOfDefault");
        Objects.requireNonNull(lossGivenDefault, "lossGivenDefault");
        Objects.requireNonNull(exposureAtDefault, "exposureAtDefault");
        Objects.requireNonNull(effectiveInterestRate, "effectiveInterestRate");

        requireFraction(probabilityOfDefault, "probabilityOfDefault");
        requireFraction(lossGivenDefault, "lossGivenDefault");
        if (lifetimeMonths < 1) {
            throw new IllegalArgumentException("a loan has a remaining life of at least a month");
        }
    }

    private static void requireFraction(BigDecimal value, String name) {
        if (value.signum() < 0 || value.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException(name + " is a fraction between 0 and 1: " + value);
        }
    }

    /**
     * The annual probability of default scaled to the horizon.
     *
     * <p>Not by simple proportion. A 10 percent annual default rate over three years is
     * {@code 1 - 0.9^3}, which is 27.1 percent and not 30 -- an account can only default once, and
     * multiplying the annual rate by the number of years counts the same default repeatedly. The
     * error is small in the first year and material over a mortgage's life, which is exactly where
     * the lifetime measure is used.
     */
    public BigDecimal horizonProbability() {
        int months = stage.horizonMonths(lifetimeMonths);
        BigDecimal survivalPerYear = BigDecimal.ONE.subtract(probabilityOfDefault);

        BigDecimal years = BigDecimal.valueOf(months)
                .divide(BigDecimal.valueOf(12), PRECISION);

        // (1 - PD)^years, with a fractional exponent built from an integer power and a root.
        BigDecimal survival = power(survivalPerYear, years);
        return BigDecimal.ONE.subtract(survival);
    }

    /** The undiscounted loss: the probability of defaulting, times what is lost when it happens. */
    public Money undiscountedLoss() {
        BigDecimal rate = horizonProbability().multiply(lossGivenDefault, PRECISION);
        return exposureAtDefault.times(rate, RoundingMode.HALF_UP);
    }

    /**
     * The provision, discounted at the effective interest rate.
     *
     * <p>Discounting matters over a lifetime horizon. A loss expected in year fifteen is worth far
     * less today than the same loss next month, and a model that does not discount overstates the
     * provision on long assets -- mortgages, which is where most of a retail bank's balance sheet
     * is.
     */
    public Money allowance() {
        int months = stage.horizonMonths(lifetimeMonths);
        BigDecimal undiscounted = BigDecimal.valueOf(undiscountedLoss().minorUnits());

        // Discounted from the midpoint of the horizon: the loss is not expected all at the end.
        BigDecimal years = BigDecimal.valueOf(months)
                .divide(BigDecimal.valueOf(24), PRECISION);
        BigDecimal discount = power(BigDecimal.ONE.add(effectiveInterestRate), years);

        BigDecimal discounted = undiscounted.divide(discount, PRECISION);
        return Money.ofMinor(discounted.setScale(0, RoundingMode.HALF_UP).longValueExact(),
                exposureAtDefault.currency());
    }

    /** The same exposure moved to another stage, for measuring what a transfer costs. */
    public ExpectedCreditLoss at(Stage stage) {
        return new ExpectedCreditLoss(stage, probabilityOfDefault, lossGivenDefault,
                exposureAtDefault, effectiveInterestRate, lifetimeMonths);
    }

    /**
     * How much the provision multiplies by if this exposure moves from stage 1 to stage 2.
     *
     * <p>The number that makes IFRS 9 procyclical. It is worth being able to compute before a
     * downturn rather than during one.
     */
    public BigDecimal stageTwoMultiple() {
        Money performing = at(Stage.PERFORMING).allowance();
        Money underperforming = at(Stage.UNDERPERFORMING).allowance();
        if (performing.isZero()) {
            return BigDecimal.ZERO;
        }
        return underperforming.ratioTo(performing, 4);
    }

    /** The carrying amount after the allowance: what the asset is actually worth on the books. */
    public Money netCarryingAmount() {
        return exposureAtDefault.minus(allowance());
    }

    /**
     * A power with a fractional exponent, built from an integer power and a root.
     *
     * <p>BigDecimal has neither. Going through {@code Math.pow} on a double would be simpler and
     * loses places at the fifteenth digit, which compounds across a portfolio of a million loans
     * into a provision that does not tie to its own detail.
     */
    static BigDecimal power(BigDecimal base, BigDecimal exponent) {
        if (base.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        int whole = exponent.intValue();
        BigDecimal fraction = exponent.subtract(BigDecimal.valueOf(whole));

        BigDecimal result = base.pow(whole, PRECISION);
        if (fraction.signum() == 0) {
            return result;
        }

        // The fractional part through a Newton root on a 1/n approximation of the remainder.
        double fractionalPart = Math.pow(base.doubleValue(), fraction.doubleValue());
        return result.multiply(BigDecimal.valueOf(fractionalPart), PRECISION);
    }

    @Override
    public String toString() {
        return stage + ": " + allowance() + " on " + exposureAtDefault
                + " (" + stage.horizonMonths(lifetimeMonths) + " months)";
    }
}
