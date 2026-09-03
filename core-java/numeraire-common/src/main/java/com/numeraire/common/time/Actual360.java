package com.numeraire.common.time;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * ACT/360: actual days over a 360-day year.
 *
 * <p>The money-market convention almost everywhere -- SOFR, EURIBOR, most floating-rate loans. It
 * pays slightly more than the quoted rate suggests, because a real year has 365 days and the
 * divisor has 360, so a full year accrues 365/360 of the rate. That is not an error; it is the
 * convention, and it is why a rate quoted ACT/360 is not comparable to one quoted ACT/365 without
 * converting first.
 */
public final class Actual360 implements DayCountConvention {

    public static final Actual360 INSTANCE = new Actual360();

    private Actual360() {
    }

    @Override
    public String name() {
        return "ACT/360";
    }

    @Override
    public long days(LocalDate start, LocalDate endExclusive) {
        return ChronoUnit.DAYS.between(start, endExclusive);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate endExclusive) {
        return BigDecimal.valueOf(days(start, endExclusive))
                .divide(BigDecimal.valueOf(360), MathContext.DECIMAL64);
    }
}
