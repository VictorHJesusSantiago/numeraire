package com.numeraire.common.time;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * ACT/365 fixed: actual days over a 365-day year, leap years included.
 *
 * <p>Fixed means the divisor stays 365 even in a leap year, so a full leap year accrues 366/365 of
 * the rate rather than exactly the rate. Sterling, the Australian and Canadian markets, and most
 * retail lending outside the money market.
 */
public final class Actual365Fixed implements DayCountConvention {

    public static final Actual365Fixed INSTANCE = new Actual365Fixed();

    private Actual365Fixed() {
    }

    @Override
    public String name() {
        return "ACT/365F";
    }

    @Override
    public long days(LocalDate start, LocalDate endExclusive) {
        return ChronoUnit.DAYS.between(start, endExclusive);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate endExclusive) {
        return BigDecimal.valueOf(days(start, endExclusive))
                .divide(BigDecimal.valueOf(365), MathContext.DECIMAL64);
    }
}
