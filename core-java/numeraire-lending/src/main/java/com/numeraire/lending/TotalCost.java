package com.numeraire.lending;

import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The CET -- custo efetivo total -- which is what a loan actually costs.
 *
 * <p>Resolution 3.517 requires it to be disclosed before a consumer credit contract is signed, and
 * the reason is that the interest rate on its own is not the price. A loan at 1.5 percent a month
 * with an opening fee, IOF, insurance and a registration charge costs considerably more than 1.5
 * percent a month, and before the CET was mandatory the fees were where competition went to hide:
 * a headline rate could be cut to nothing and made back on charges.
 *
 * <p>The CET is the internal rate of return of the whole cash flow -- what the borrower actually
 * receives, against everything they actually pay. It has no closed form, so it is solved
 * numerically. That is the entire difficulty and it is why the figure is so often computed wrongly:
 * the temptation is to add the fees to the interest rate, which understates the cost, because a fee
 * paid at the outset is financed for the whole life of the loan.
 *
 * <p><b>What goes into the flow decides the answer more than the arithmetic does.</b> An opening
 * fee deducted from the amount released is not the same as one added to the balance, and insurance
 * paid monthly is not the same as insurance financed. Each is a different cash flow and a different
 * CET, which is why the regulation specifies what must be included rather than leaving it to the
 * lender.
 */
public final class TotalCost {

    private static final MathContext PRECISION = new MathContext(20, RoundingMode.HALF_EVEN);

    /** Where the numerical solution gives up. Far tighter than any disclosure needs. */
    private static final BigDecimal TOLERANCE = new BigDecimal("1E-12");
    private static final int MAX_ITERATIONS = 200;

    private final Money released;
    private final List<Money> payments;

    private TotalCost(Money released, List<Money> payments) {
        this.released = released;
        this.payments = List.copyOf(payments);
    }

    /**
     * The cash flow as the borrower experiences it.
     *
     * @param released what actually reaches the borrower, after any fee deducted at the outset
     * @param payments every instalment, in order, including anything bundled into them
     */
    public static TotalCost of(Money released, List<Money> payments) {
        Objects.requireNonNull(released, "released");
        Objects.requireNonNull(payments, "payments");
        if (!released.isPositive()) {
            throw new IllegalArgumentException("nothing was released: " + released);
        }
        if (payments.isEmpty()) {
            throw new IllegalArgumentException("a loan with no payments has no cost");
        }
        return new TotalCost(released, payments);
    }

    /**
     * Builds the flow from a schedule and the charges around it.
     *
     * @param schedule the instalments as contracted
     * @param feesDeductedUpFront charges taken out of the amount released
     * @param feesPerInstalment charges added to every instalment -- insurance, typically
     */
    public static TotalCost fromSchedule(
            AmortizationSchedule schedule,
            Money feesDeductedUpFront,
            Money feesPerInstalment) {
        Money released = schedule.principal().minus(feesDeductedUpFront);
        List<Money> payments = new ArrayList<>(schedule.count());
        for (Instalment instalment : schedule.instalments()) {
            payments.add(instalment.payment().plus(feesPerInstalment));
        }
        return of(released, payments);
    }

    // ------------------------------------------------------------------ solving

    /**
     * The monthly rate at which the flow discounts to zero, by bisection.
     *
     * <p>Bisection rather than Newton-Raphson, deliberately. Newton converges faster and can walk
     * off to a negative rate or diverge entirely on a flow with an early large payment, and a CET
     * that occasionally returns nonsense is worse than one that always takes forty iterations.
     *
     * <p>The function is monotonic over the bracket, so bisection cannot fail to converge, and the
     * direction is worth being explicit about because it is easy to assume backwards: the present
     * value here is what was released less the discounted payments, so it <b>rises</b> with the
     * rate. At a rate of zero it is negative -- the borrower pays back more than they received --
     * and as the rate grows the payments discount towards nothing and it approaches the amount
     * released. The root is where it crosses zero from below.
     */
    public BigDecimal monthlyRate() {
        BigDecimal low = BigDecimal.ZERO;
        BigDecimal high = BigDecimal.ONE;

        // At a zero rate the present value is negative for any real loan. If it is positive, the
        // payments total less than what was released -- the loan pays back less than it lent, and
        // there is no positive rate that fits.
        if (presentValue(low).signum() > 0) {
            throw new IllegalStateException(
                    "the payments total less than the amount released; this flow has no cost");
        }
        while (presentValue(high).signum() < 0) {
            high = high.multiply(BigDecimal.valueOf(2));
            if (high.compareTo(BigDecimal.valueOf(100)) > 0) {
                throw new IllegalStateException("no rate below 10,000 percent a month fits this flow");
            }
        }

        for (int iteration = 0; iteration < MAX_ITERATIONS; iteration++) {
            BigDecimal middle = low.add(high).divide(BigDecimal.valueOf(2), PRECISION);
            BigDecimal value = presentValue(middle);

            if (value.abs().compareTo(TOLERANCE) < 0
                    || high.subtract(low).compareTo(TOLERANCE) < 0) {
                return middle;
            }
            if (value.signum() < 0) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return low.add(high).divide(BigDecimal.valueOf(2), PRECISION);
    }

    /**
     * The present value of the flow at a given monthly rate: released, less the discounted
     * payments.
     *
     * <p>Zero at the CET, by definition. Negative below it and positive above -- the payments
     * outweigh the release at low rates and discount away at high ones.
     */
    BigDecimal presentValue(BigDecimal monthlyRate) {
        BigDecimal total = BigDecimal.valueOf(released.minorUnits());
        BigDecimal factor = BigDecimal.ONE.add(monthlyRate);
        BigDecimal discount = BigDecimal.ONE;

        for (Money payment : payments) {
            discount = discount.multiply(factor, PRECISION);
            total = total.subtract(
                    BigDecimal.valueOf(payment.minorUnits()).divide(discount, PRECISION));
        }
        return total;
    }

    /** The CET as an annual rate, which is the form the regulation requires it disclosed in. */
    public BigDecimal annualRate() {
        return BigDecimal.ONE.add(monthlyRate()).pow(12, PRECISION).subtract(BigDecimal.ONE);
    }

    /** The monthly CET as a percentage, rounded the way a contract states it. */
    public BigDecimal monthlyPercent() {
        return monthlyRate().multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
    }

    /** The annual CET as a percentage. */
    public BigDecimal annualPercent() {
        return annualRate().multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
    }

    /** Everything the borrower pays. */
    public Money totalPaid() {
        return Money.sum(released.currency(), payments);
    }

    /** What the loan costs in money: everything paid, less what was received. */
    public Money totalCost() {
        return totalPaid().minus(released);
    }

    public Money released() {
        return released;
    }

    public List<Money> payments() {
        return payments;
    }

    @Override
    public String toString() {
        return "CET " + monthlyPercent() + "% a.m. / " + annualPercent() + "% a.a. on "
                + released + " repaid with " + totalPaid();
    }
}
