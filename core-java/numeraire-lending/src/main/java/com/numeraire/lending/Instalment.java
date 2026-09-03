package com.numeraire.lending;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.Objects;

/**
 * One line of an amortisation schedule.
 *
 * <p>The identity that must hold on every line: payment equals principal plus interest, and the
 * closing balance equals the opening balance less the principal. Both are checked here rather than
 * trusted, because a schedule is generated once and read for thirty years, and a line that does not
 * add up is found by the borrower.
 */
public record Instalment(
        int number,
        LocalDate dueDate,
        Money openingBalance,
        Money payment,
        Money principal,
        Money interest,
        Money closingBalance) {

    public Instalment {
        Objects.requireNonNull(dueDate, "dueDate");
        Objects.requireNonNull(openingBalance, "openingBalance");
        Objects.requireNonNull(payment, "payment");
        Objects.requireNonNull(principal, "principal");
        Objects.requireNonNull(interest, "interest");
        Objects.requireNonNull(closingBalance, "closingBalance");

        if (!payment.equals(principal.plus(interest))) {
            throw new IllegalArgumentException("instalment " + number + " pays " + payment
                    + " and is made of " + principal + " plus " + interest);
        }
        if (!closingBalance.equals(openingBalance.minus(principal))) {
            throw new IllegalArgumentException("instalment " + number + " opens at "
                    + openingBalance + ", repays " + principal + " and closes at " + closingBalance);
        }
        if (closingBalance.isNegative()) {
            throw new IllegalArgumentException(
                    "instalment " + number + " repays more than is owed");
        }
    }

    /** What fraction of this payment is interest rather than repayment. */
    public java.math.BigDecimal interestShare() {
        if (payment.isZero()) {
            return java.math.BigDecimal.ZERO;
        }
        return interest.ratioTo(payment, 6);
    }

    public boolean isFinal() {
        return closingBalance.isZero();
    }

    @Override
    public String toString() {
        return number + " " + dueDate + " " + payment
                + " (" + principal + " + " + interest + ") -> " + closingBalance;
    }
}
