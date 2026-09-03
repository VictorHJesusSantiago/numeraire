package com.numeraire.common.time;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;

/**
 * 30E/360, the European variant: both ends on the thirty-first become the thirtieth.
 *
 * <p>The difference from the US rule is one line and it is a real difference. Under 30/360 an end
 * date on the thirty-first is only adjusted when the start was the thirtieth or thirty-first;
 * here it always is. A period from the fifteenth of January to the thirty-first of March counts 76
 * days under the US rule and 75 under this one.
 */
public final class ThirtyE360 implements DayCountConvention {

    public static final ThirtyE360 INSTANCE = new ThirtyE360();

    private ThirtyE360() {
    }

    @Override
    public String name() {
        return "30E/360";
    }

    @Override
    public long days(LocalDate start, LocalDate endExclusive) {
        int startDay = Math.min(start.getDayOfMonth(), 30);
        int endDay = Math.min(endExclusive.getDayOfMonth(), 30);

        return 360L * (endExclusive.getYear() - start.getYear())
                + 30L * (endExclusive.getMonthValue() - start.getMonthValue())
                + (endDay - startDay);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate endExclusive) {
        return BigDecimal.valueOf(days(start, endExclusive))
                .divide(BigDecimal.valueOf(360), MathContext.DECIMAL64);
    }
}
