package com.numeraire.lending;

import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * IOF on a credit operation: the tax that turns a quoted rate into a different one.
 *
 * <p>Two components, and they behave differently:
 *
 * <ul>
 *   <li>a <b>fixed</b> component, a flat percentage of the principal, charged once
 *   <li>a <b>daily</b> component, charged per day the money is outstanding, and <b>capped at 365
 *       days</b>
 * </ul>
 *
 * <p>The cap is the part that gets missed, and missing it overcharges every loan longer than a
 * year -- which is most of them. A five-year loan pays the daily rate for one year, not five. The
 * error is invisible on a twelve-month test and material on a mortgage.
 *
 * <p>The daily component is charged on each instalment's principal for the days that instalment is
 * outstanding, not on the whole balance for the whole term. That distinction matters: the later
 * instalments are outstanding longer, so they carry more tax, and computing it on the total
 * principal over the full term overstates it substantially.
 *
 * <p>The rates here are the ones in force for an individual borrower. They are set by decree and
 * change -- they were reduced to zero during 2020 and restored afterwards -- so they are parameters
 * with defaults rather than constants.
 */
public record Iof(BigDecimal fixedRate, BigDecimal dailyRate, int cappedDays) {

    /** The daily component is capped at a year, however long the loan runs. */
    public static final int DEFAULT_CAP_DAYS = 365;

    public Iof {
        Objects.requireNonNull(fixedRate, "fixedRate");
        Objects.requireNonNull(dailyRate, "dailyRate");
        if (fixedRate.signum() < 0 || dailyRate.signum() < 0) {
            throw new IllegalArgumentException("a tax rate is not negative");
        }
        if (cappedDays < 1) {
            throw new IllegalArgumentException("the cap is at least a day");
        }
    }

    /** The rates for an individual borrower: 0.38 percent fixed and 0.0082 percent a day. */
    public static Iof forIndividual() {
        return new Iof(new BigDecimal("0.0038"), new BigDecimal("0.000082"), DEFAULT_CAP_DAYS);
    }

    /** The rates for a company: the same fixed component and half the daily one. */
    public static Iof forCompany() {
        return new Iof(new BigDecimal("0.0038"), new BigDecimal("0.000041"), DEFAULT_CAP_DAYS);
    }

    /** No tax, as during the 2020 suspension. */
    public static Iof none() {
        return new Iof(BigDecimal.ZERO, BigDecimal.ZERO, DEFAULT_CAP_DAYS);
    }

    /** The fixed component: a flat percentage of the principal, once. */
    public Money fixedComponent(Money principal) {
        return principal.times(fixedRate, RoundingMode.HALF_UP);
    }

    /**
     * The daily component on one instalment, for the days it is outstanding.
     *
     * <p>Capped, which is what makes a long loan pay a year's worth rather than its whole term's.
     */
    public Money dailyComponent(Money principalPortion, LocalDate released, LocalDate due) {
        long days = ChronoUnit.DAYS.between(released, due);
        if (days <= 0) {
            return Money.zero(principalPortion.currency());
        }
        long chargeable = Math.min(days, cappedDays);
        return principalPortion.times(
                dailyRate.multiply(BigDecimal.valueOf(chargeable)), RoundingMode.HALF_UP);
    }

    /**
     * The whole tax on a schedule.
     *
     * <p>Computed instalment by instalment, because each one's principal is outstanding for a
     * different length of time. Applying the daily rate to the full principal over the full term
     * -- the obvious shortcut -- overstates it by a wide margin, since most of the principal is
     * repaid long before maturity.
     */
    public Money on(AmortizationSchedule schedule, LocalDate released) {
        Money total = fixedComponent(schedule.principal());
        for (Instalment instalment : schedule.instalments()) {
            total = total.plus(dailyComponent(instalment.principal(), released, instalment.dueDate()));
        }
        return total;
    }

    /** The tax as a fraction of the principal, for comparing loans. */
    public BigDecimal effectiveRateOn(AmortizationSchedule schedule, LocalDate released) {
        return on(schedule, released).ratioTo(schedule.principal(), 6);
    }

    @Override
    public String toString() {
        return "IOF " + fixedRate.multiply(BigDecimal.valueOf(100)).toPlainString() + "% + "
                + dailyRate.multiply(BigDecimal.valueOf(100)).toPlainString() + "%/day"
                + " capped at " + cappedDays + " days";
    }
}
