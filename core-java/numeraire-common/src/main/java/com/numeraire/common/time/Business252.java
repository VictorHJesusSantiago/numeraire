package com.numeraire.common.time;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.Objects;

/**
 * BUS/252: business days over 252, the convention the entire Brazilian market runs on.
 *
 * <p>Everything priced off the CDI or the Selic uses it -- CDBs, LCIs, debentures, swaps, and the
 * floating leg of most corporate loans. It is the only common convention whose day count depends on
 * a holiday calendar rather than on arithmetic, which is why it carries one and why
 * {@link #needsCalendar()} is true: a Carnival Tuesday accrues nothing, and a system that counts
 * calendar days instead pays interest on days the market was closed.
 *
 * <p>252 is the approximate number of business days in a Brazilian year. It is a fixed divisor and
 * not the actual count for the year in question, so a year with 253 business days accrues slightly
 * more than the quoted rate. That is the convention, not a defect.
 *
 * <p>Rates on this basis are also compounded rather than simple: a CDI of 10.65 percent a year over
 * one day is the 252nd root of 1.1065, not 10.65 divided by 252. That belongs to the rate type
 * rather than here, but it is the reason the year fraction is exact to many places.
 */
public final class Business252 implements DayCountConvention {

    private final BusinessCalendar calendar;

    public Business252(BusinessCalendar calendar) {
        this.calendar = Objects.requireNonNull(calendar, "calendar");
    }

    /** The Brazilian national calendar, which is what BUS/252 means unless stated otherwise. */
    public static Business252 brazil(int fromYear, int toYear) {
        return new Business252(BusinessCalendar.brazil(fromYear, toYear));
    }

    public BusinessCalendar calendar() {
        return calendar;
    }

    @Override
    public String name() {
        return "BUS/252";
    }

    @Override
    public boolean needsCalendar() {
        return true;
    }

    @Override
    public long days(LocalDate start, LocalDate endExclusive) {
        return calendar.businessDaysBetween(start, endExclusive);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate endExclusive) {
        return BigDecimal.valueOf(days(start, endExclusive))
                .divide(BigDecimal.valueOf(252), MathContext.DECIMAL128);
    }
}
