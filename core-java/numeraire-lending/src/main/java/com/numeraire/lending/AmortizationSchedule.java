package com.numeraire.lending;

import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A loan's instalments, under either of the two systems Brazilian lending uses.
 *
 * <p><b>Price</b> keeps the instalment constant and lets the split between interest and principal
 * move: early instalments are mostly interest, later ones mostly principal. <b>SAC</b> keeps the
 * principal constant and lets the instalment fall, so the first payment is the largest.
 *
 * <p>SAC pays less total interest, because principal comes down faster. It is also harder to
 * qualify for, because affordability is assessed on the first instalment and that is the highest
 * one. Which system a borrower gets is a real economic difference and not a presentational choice --
 * on a twenty-year mortgage the totals differ by a substantial fraction of the loan.
 *
 * <p><b>The last instalment absorbs the rounding.</b> Every instalment is rounded to the centavo,
 * the rounding errors accumulate across four hundred and twenty payments, and without the
 * adjustment the closing balance is a few centavos away from zero -- a loan that never quite pays
 * off, a lien that cannot be released, and a customer who is told they still owe seven centavos.
 * The residue is put on the final payment, which is what every real amortisation system does.
 */
public final class AmortizationSchedule {

    private static final MathContext PRECISION = new MathContext(24, RoundingMode.HALF_EVEN);

    private final Money principal;
    private final InterestRate rate;
    private final int instalments;
    private final System system;
    private final List<Instalment> schedule;

    public enum System {
        /** Tabela Price: the instalment is constant. */
        PRICE,
        /** Sistema de Amortizacao Constante: the principal repaid each period is constant. */
        SAC
    }

    private AmortizationSchedule(
            Money principal, InterestRate rate, int instalments, System system,
            List<Instalment> schedule) {
        this.principal = principal;
        this.rate = rate;
        // The actual number of lines, which is the requested count unless rounding closed the
        // loan early. Reporting the requested figure would describe a schedule that is not here.
        this.instalments = schedule.size();
        this.system = system;
        this.schedule = List.copyOf(schedule);
    }

    // ------------------------------------------------------------------ building

    public static AmortizationSchedule price(
            Money principal, InterestRate monthlyRate, int instalments, LocalDate firstDueDate) {
        return build(principal, monthlyRate, instalments, firstDueDate, System.PRICE);
    }

    public static AmortizationSchedule sac(
            Money principal, InterestRate monthlyRate, int instalments, LocalDate firstDueDate) {
        return build(principal, monthlyRate, instalments, firstDueDate, System.SAC);
    }

    private static AmortizationSchedule build(
            Money principal, InterestRate rate, int instalments, LocalDate firstDueDate,
            System system) {
        Objects.requireNonNull(principal, "principal");
        Objects.requireNonNull(rate, "rate");
        Objects.requireNonNull(firstDueDate, "firstDueDate");
        if (!principal.isPositive()) {
            throw new IllegalArgumentException("a loan is a positive amount: " + principal);
        }
        if (instalments < 1) {
            throw new IllegalArgumentException("a loan has at least one instalment");
        }

        InterestRate monthly = rate.per(InterestRate.Period.MONTHLY);
        List<Instalment> schedule = new ArrayList<>(instalments);
        Money balance = principal;

        Money constantPayment = system == System.PRICE
                ? pricePayment(principal, monthly, instalments)
                : null;
        Money constantPrincipal = system == System.SAC
                ? principal.dividedBy(instalments, RoundingMode.DOWN)
                : null;

        for (int number = 1; number <= instalments; number++) {
            Money interest = balance.times(monthly.rate(), RoundingMode.HALF_EVEN);
            Money principalPart;
            Money payment;

            if (number == instalments) {
                // The last instalment clears whatever is left, exactly. This is where every
                // centavo of accumulated rounding lands, and it is the reason the closing balance
                // is zero rather than nearly zero.
                principalPart = balance;
                payment = principalPart.plus(interest);
            } else if (system == System.PRICE) {
                payment = constantPayment;
                principalPart = payment.minus(interest);
            } else {
                principalPart = constantPrincipal;
                payment = principalPart.plus(interest);
            }

            // The instalment is rounded to the centavo, and over a long schedule at a low rate the
            // rounding accumulates enough that the principal portion can exceed what is still owed
            // before the final payment falls due. Capping it here means the loan closes early
            // rather than producing a negative balance; the schedule is truncated below, because a
            // debt that is repaid is repaid and further instalments would collect money that is
            // not owed.
            if (principalPart.isGreaterThan(balance)) {
                principalPart = balance;
                payment = principalPart.plus(interest);
            }

            Money closing = balance.minus(principalPart);
            schedule.add(new Instalment(
                    number,
                    firstDueDate.plusMonths(number - 1L),
                    balance,
                    payment,
                    principalPart,
                    interest,
                    closing));
            balance = closing;

            if (balance.isZero()) {
                break;
            }
        }

        if (!balance.isZero()) {
            throw new IllegalStateException(
                    "the schedule closes at " + balance + " rather than zero");
        }
        return new AmortizationSchedule(principal, rate, schedule.size(), system, schedule);
    }

    /**
     * The Price instalment: {@code P * i / (1 - (1+i)^-n)}.
     *
     * <p>Computed as {@code P * i * (1+i)^n / ((1+i)^n - 1)} to keep everything in positive powers,
     * because BigDecimal has no negative exponent and inverting first loses places.
     */
    static Money pricePayment(Money principal, InterestRate monthly, int instalments) {
        if (monthly.rate().signum() == 0) {
            return principal.dividedBy(instalments, RoundingMode.HALF_EVEN);
        }
        BigDecimal factor = monthly.growthFactor().pow(instalments, PRECISION);
        BigDecimal payment = monthly.rate()
                .multiply(factor, PRECISION)
                .divide(factor.subtract(BigDecimal.ONE), PRECISION);
        return principal.times(payment, RoundingMode.HALF_UP);
    }

    // ------------------------------------------------------------------ reading

    public List<Instalment> instalments() {
        return schedule;
    }

    public Instalment instalment(int number) {
        return schedule.get(number - 1);
    }

    public Money principal() {
        return principal;
    }

    public InterestRate rate() {
        return rate;
    }

    public System system() {
        return system;
    }

    public int count() {
        return instalments;
    }

    /** Everything the borrower pays, principal and interest together. */
    public Money totalPaid() {
        Money total = Money.zero(principal.currency());
        for (Instalment instalment : schedule) {
            total = total.plus(instalment.payment());
        }
        return total;
    }

    /** The interest alone: what the loan costs. */
    public Money totalInterest() {
        return totalPaid().minus(principal);
    }

    /** The sum of the principal portions, which must be exactly the amount lent. */
    public Money totalPrincipal() {
        Money total = Money.zero(principal.currency());
        for (Instalment instalment : schedule) {
            total = total.plus(instalment.principal());
        }
        return total;
    }

    /** The balance still owed after the given instalment has been paid. */
    public Money balanceAfter(int instalmentNumber) {
        if (instalmentNumber <= 0) {
            return principal;
        }
        return schedule.get(Math.min(instalmentNumber, instalments) - 1).closingBalance();
    }

    /**
     * What it costs to settle the loan early, immediately after the given instalment.
     *
     * <p>The outstanding balance and nothing more. Brazilian law entitles the borrower to a
     * proportional rebate of the interest that has not yet accrued, so settling early costs the
     * principal that is left rather than the sum of the remaining instalments -- which would charge
     * for time the borrower is not taking.
     */
    public Money earlySettlement(int afterInstalment) {
        return balanceAfter(afterInstalment);
    }

    /** The interest the borrower does not pay by settling early. */
    public Money interestRebate(int afterInstalment) {
        Money remainingPayments = Money.zero(principal.currency());
        for (int number = afterInstalment + 1; number <= instalments; number++) {
            remainingPayments = remainingPayments.plus(schedule.get(number - 1).payment());
        }
        return remainingPayments.minus(balanceAfter(afterInstalment));
    }

    /** A fixed-width rendering, the way a schedule is actually read. */
    public String render() {
        StringBuilder text = new StringBuilder();
        text.append(system).append(" -- ").append(principal).append(" over ")
                .append(instalments).append(" at ").append(rate).append('\n');
        text.append(String.format("%4s %12s %12s %12s %12s %14s%n",
                "n", "due", "payment", "principal", "interest", "balance"));
        for (Instalment instalment : schedule) {
            text.append(String.format("%4d %12s %12s %12s %12s %14s%n",
                    instalment.number(),
                    instalment.dueDate(),
                    instalment.payment().toDecimal().toPlainString(),
                    instalment.principal().toDecimal().toPlainString(),
                    instalment.interest().toDecimal().toPlainString(),
                    instalment.closingBalance().toDecimal().toPlainString()));
        }
        text.append(String.format("%4s %12s %12s %12s %12s%n", "", "",
                totalPaid().toDecimal().toPlainString(),
                totalPrincipal().toDecimal().toPlainString(),
                totalInterest().toDecimal().toPlainString()));
        return text.toString();
    }

    @Override
    public String toString() {
        return system + "[" + principal + " over " + instalments + ", total " + totalPaid() + "]";
    }
}
