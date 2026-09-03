package com.numeraire.common.time;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;

/**
 * 30/360 US, also called bond basis: every month is thirty days and every year three hundred sixty.
 *
 * <p>It exists because it makes every coupon period identical. A semi-annual bond pays exactly half
 * the annual coupon each time regardless of which months the period spans, which is what a bond
 * holder expects and what ACT/365 does not give -- under an actual count a February-to-August
 * period is shorter than an August-to-February one and the coupons differ.
 *
 * <p>The end-of-month rules are the fiddly part and they are not symmetric: a start date on the
 * thirty-first becomes the thirtieth, and an end date on the thirty-first becomes the thirtieth
 * only when the start was already the thirtieth or thirty-first. Getting that backwards produces a
 * coupon that is one day out, twice a year, forever.
 */
public final class Thirty360 implements DayCountConvention {

    public static final Thirty360 INSTANCE = new Thirty360();

    private Thirty360() {
    }

    @Override
    public String name() {
        return "30/360";
    }

    @Override
    public long days(LocalDate start, LocalDate endExclusive) {
        int startDay = start.getDayOfMonth();
        int endDay = endExclusive.getDayOfMonth();

        if (startDay == 31) {
            startDay = 30;
        }
        if (endDay == 31 && startDay == 30) {
            endDay = 30;
        }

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
