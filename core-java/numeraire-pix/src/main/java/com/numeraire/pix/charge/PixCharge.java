package com.numeraire.pix.charge;

import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;

/**
 * Pix Cobrança: a Pix with a due date, and therefore with interest, a fine and a discount.
 *
 * <p>An immediate Pix is a single amount. A charge is a schedule: pay before the due date and there
 * may be a discount, pay after and there is a fine plus interest that accrues daily. The amount
 * owed is a function of the day it is paid, which is why the QR code carries the rules rather than
 * a number.
 *
 * <p>Three things the specification fixes and implementations get wrong:
 *
 * <ol>
 *   <li><b>The fine is charged once and the interest daily.</b> A fine of 2 percent is 2 percent,
 *       not 2 percent a day; interest of 1 percent a month is a per-day fraction of it. Applying
 *       the fine per day turns a month's delay into a 60 percent penalty and is illegal.
 *   <li><b>Interest runs from the day after the due date.</b> Paying on the due date itself is
 *       paying on time, and charging a day's interest for it is the commonest arithmetic error in
 *       Brazilian billing.
 *   <li><b>The consumer fine is capped at 2 percent.</b> The Código de Defesa do Consumidor says
 *       so, and a system that lets a biller set 10 percent produces charges that are not
 *       collectable.
 * </ol>
 */
public record PixCharge(
        String transactionId,
        Money principal,
        LocalDate dueDate,
        int validityDaysAfterDue,
        Fine fine,
        Interest interest,
        Discount discount) {

    /** The consumer protection code's cap on a late-payment fine. */
    public static final BigDecimal CONSUMER_FINE_CAP = new BigDecimal("0.02");

    /** How the fine is expressed. */
    public record Fine(Mode mode, BigDecimal value) {

        public enum Mode {
            /** No fine. */
            NONE,
            /** A fixed amount in minor units. */
            FIXED,
            /** A percentage of the principal, charged once. */
            PERCENT
        }

        public static Fine none() {
            return new Fine(Mode.NONE, BigDecimal.ZERO);
        }

        public static Fine percent(String value) {
            BigDecimal rate = new BigDecimal(value).divide(BigDecimal.valueOf(100));
            if (rate.compareTo(CONSUMER_FINE_CAP) > 0) {
                throw new IllegalArgumentException("a consumer fine is capped at 2 percent and "
                        + "this is " + value + "; a higher one produces charges that are not "
                        + "collectable");
            }
            return new Fine(Mode.PERCENT, rate);
        }

        public static Fine fixed(Money amount) {
            return new Fine(Mode.FIXED, BigDecimal.valueOf(amount.minorUnits()));
        }

        /** Charged once, whatever the delay. Applying it per day is illegal. */
        Money on(Money principal, boolean late) {
            if (!late || mode == Mode.NONE) {
                return Money.zero(principal.currency());
            }
            return mode == Mode.FIXED
                    ? Money.ofMinor(value.longValueExact(), principal.currency())
                    : principal.times(value, RoundingMode.HALF_UP);
        }
    }

    /** How interest accrues. */
    public record Interest(Mode mode, BigDecimal monthlyRate) {

        public enum Mode {
            NONE,
            /** Simple: the rate applies to the principal only. */
            SIMPLE_MONTHLY,
            /** Compound: it applies to the accumulated balance. */
            COMPOUND_MONTHLY
        }

        public static Interest none() {
            return new Interest(Mode.NONE, BigDecimal.ZERO);
        }

        public static Interest simple(String monthlyPercent) {
            return new Interest(Mode.SIMPLE_MONTHLY,
                    new BigDecimal(monthlyPercent).divide(BigDecimal.valueOf(100)));
        }

        public static Interest compound(String monthlyPercent) {
            return new Interest(Mode.COMPOUND_MONTHLY,
                    new BigDecimal(monthlyPercent).divide(BigDecimal.valueOf(100)));
        }

        /**
         * Interest for a number of days late.
         *
         * <p>Daily, from a monthly rate divided by thirty. A month is thirty days for this purpose
         * regardless of how many it actually has, which is the convention and not an approximation
         * anybody is free to improve on.
         */
        Money over(Money principal, long daysLate) {
            if (mode == Mode.NONE || daysLate <= 0) {
                return Money.zero(principal.currency());
            }
            BigDecimal daily = monthlyRate.divide(BigDecimal.valueOf(30), 12, RoundingMode.HALF_EVEN);

            if (mode == Mode.SIMPLE_MONTHLY) {
                return principal.times(
                        daily.multiply(BigDecimal.valueOf(daysLate)), RoundingMode.HALF_UP);
            }
            BigDecimal factor = BigDecimal.ONE.add(daily)
                    .pow((int) Math.min(daysLate, 10_000),
                            new java.math.MathContext(20, RoundingMode.HALF_EVEN))
                    .subtract(BigDecimal.ONE);
            return principal.times(factor, RoundingMode.HALF_UP);
        }
    }

    /** A discount for paying early. */
    public record Discount(LocalDate until, BigDecimal percent) {

        public static Discount none() {
            return new Discount(LocalDate.MIN, BigDecimal.ZERO);
        }

        public static Discount percentUntil(String value, LocalDate until) {
            return new Discount(until, new BigDecimal(value).divide(BigDecimal.valueOf(100)));
        }

        Money on(Money principal, LocalDate paidOn) {
            if (percent.signum() == 0 || paidOn.isAfter(until)) {
                return Money.zero(principal.currency());
            }
            return principal.times(percent, RoundingMode.HALF_UP);
        }
    }

    public PixCharge {
        Objects.requireNonNull(transactionId, "transactionId");
        Objects.requireNonNull(principal, "principal");
        Objects.requireNonNull(dueDate, "dueDate");
        if (!principal.isPositive()) {
            throw new IllegalArgumentException("a charge is a positive amount");
        }
        if (validityDaysAfterDue < 0) {
            throw new IllegalArgumentException("a validity period is not negative");
        }
    }

    public static PixCharge of(String transactionId, Money principal, LocalDate dueDate) {
        return new PixCharge(transactionId, principal, dueDate, 30,
                Fine.none(), Interest.none(), Discount.none());
    }

    public PixCharge withFine(Fine fine) {
        return new PixCharge(transactionId, principal, dueDate, validityDaysAfterDue,
                fine, interest, discount);
    }

    public PixCharge withInterest(Interest interest) {
        return new PixCharge(transactionId, principal, dueDate, validityDaysAfterDue,
                fine, interest, discount);
    }

    public PixCharge withDiscount(Discount discount) {
        return new PixCharge(transactionId, principal, dueDate, validityDaysAfterDue,
                fine, interest, discount);
    }

    public PixCharge validFor(int days) {
        return new PixCharge(transactionId, principal, dueDate, days, fine, interest, discount);
    }

    // ------------------------------------------------------------------ the arithmetic

    /**
     * How many days late a payment is.
     *
     * <p>Zero on the due date itself. Paying on the due date is paying on time, and counting it as
     * a day late is the commonest arithmetic error in Brazilian billing.
     */
    public long daysLate(LocalDate paidOn) {
        return Math.max(0, ChronoUnit.DAYS.between(dueDate, paidOn));
    }

    public boolean isLate(LocalDate paidOn) {
        return daysLate(paidOn) > 0;
    }

    /** What is owed on a given day. */
    public Settlement settlementOn(LocalDate paidOn) {
        long late = daysLate(paidOn);
        Money fineAmount = fine.on(principal, late > 0);
        Money interestAmount = interest.over(principal, late);
        Money discountAmount = discount.on(principal, paidOn);

        Money total = principal.plus(fineAmount).plus(interestAmount).minus(discountAmount);
        return new Settlement(paidOn, late, principal, fineAmount, interestAmount,
                discountAmount, total);
    }

    /** What a payer owes, broken out so a receipt can show it. */
    public record Settlement(
            LocalDate paidOn,
            long daysLate,
            Money principal,
            Money fine,
            Money interest,
            Money discount,
            Money total) {

        public boolean isLate() {
            return daysLate > 0;
        }

        public boolean hasDiscount() {
            return discount.isPositive();
        }
    }

    /** The last day the charge can be paid at all. */
    public LocalDate expiresOn() {
        return dueDate.plusDays(validityDaysAfterDue);
    }

    public boolean isExpiredOn(LocalDate date) {
        return date.isAfter(expiresOn());
    }

    public Optional<LocalDate> discountDeadline() {
        return discount.percent().signum() == 0
                ? Optional.empty()
                : Optional.of(discount.until());
    }

    @Override
    public String toString() {
        return "PixCharge[" + transactionId + " " + principal + " due " + dueDate
                + ", valid to " + expiresOn() + "]";
    }
}
