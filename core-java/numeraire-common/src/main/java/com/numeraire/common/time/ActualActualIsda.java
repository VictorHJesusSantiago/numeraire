package com.numeraire.common.time;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.Year;
import java.time.temporal.ChronoUnit;

/**
 * ACT/ACT ISDA: the days in each calendar year, each over that year's own length.
 *
 * <p>The only convention that treats a leap year as actually having 366 days. A period spanning a
 * year boundary is split at it, and each piece is divided by the length of the year it falls in --
 * so a period running from December 2023 into January 2024 divides part by 365 and part by 366.
 *
 * <p>The naive implementation divides the whole span by 365, or by 366 if either end is in a leap
 * year, and is wrong for every period that crosses a boundary. Government bonds are priced on this
 * convention, so the error lands on the largest notionals in the book.
 */
public final class ActualActualIsda implements DayCountConvention {

    public static final ActualActualIsda INSTANCE = new ActualActualIsda();

    private ActualActualIsda() {
    }

    @Override
    public String name() {
        return "ACT/ACT ISDA";
    }

    @Override
    public long days(LocalDate start, LocalDate endExclusive) {
        return ChronoUnit.DAYS.between(start, endExclusive);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate endExclusive) {
        if (endExclusive.isBefore(start)) {
            return yearFraction(endExclusive, start).negate();
        }
        if (start.getYear() == endExclusive.getYear()) {
            return fractionWithinOneYear(start, endExclusive, start.getYear());
        }

        BigDecimal total = BigDecimal.ZERO;
        for (int year = start.getYear(); year <= endExclusive.getYear(); year++) {
            LocalDate from = year == start.getYear() ? start : LocalDate.of(year, 1, 1);
            LocalDate to = year == endExclusive.getYear()
                    ? endExclusive
                    : LocalDate.of(year + 1, 1, 1);
            total = total.add(fractionWithinOneYear(from, to, year));
        }
        return total;
    }

    private BigDecimal fractionWithinOneYear(LocalDate from, LocalDate to, int year) {
        int lengthOfYear = Year.isLeap(year) ? 366 : 365;
        return BigDecimal.valueOf(ChronoUnit.DAYS.between(from, to))
                .divide(BigDecimal.valueOf(lengthOfYear), MathContext.DECIMAL64);
    }
}
