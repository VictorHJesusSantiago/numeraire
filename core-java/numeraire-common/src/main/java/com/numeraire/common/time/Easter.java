package com.numeraire.common.time;

import java.time.LocalDate;

/**
 * Easter Sunday, by the anonymous Gregorian computus.
 *
 * <p>A banking calendar needs this, which is a strange thing to discover. Four Brazilian national
 * holidays have no fixed date and are defined relative to Easter -- Good Friday two days before,
 * Carnival Monday and Tuesday forty-eight and forty-seven days before, Corpus Christi sixty days
 * after -- and on those days the SPB does not settle, the SPI does not clear TEDs, and a payment
 * dated then has to move. Hardcoding a table of dates works until the table runs out, which it does
 * quietly, in production, on a date nobody is looking at.
 *
 * <p>The algorithm is the one published in Nature in 1876. It is exact for the entire Gregorian
 * calendar and involves no floating point.
 */
public final class Easter {

    private Easter() {
    }

    /** Easter Sunday in the given year, in the Gregorian calendar. */
    public static LocalDate sunday(int year) {
        if (year < 1583) {
            throw new IllegalArgumentException(
                    "the Gregorian computus does not apply before 1583: " + year);
        }
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }

    /** Two days before Easter. A national holiday in Brazil and a bank holiday across Europe. */
    public static LocalDate goodFriday(int year) {
        return sunday(year).minusDays(2);
    }

    /** Forty-eight days before Easter. */
    public static LocalDate carnivalMonday(int year) {
        return sunday(year).minusDays(48);
    }

    /** Forty-seven days before Easter -- the Tuesday, which is the one that is observed. */
    public static LocalDate carnivalTuesday(int year) {
        return sunday(year).minusDays(47);
    }

    /**
     * Ash Wednesday, forty-six days before Easter.
     *
     * <p>Not a holiday, and it is here because the banking convention treats it as a half day:
     * branches and the clearing open at noon. A payment cut-off that ignores it is wrong by a
     * morning once a year.
     */
    public static LocalDate ashWednesday(int year) {
        return sunday(year).minusDays(46);
    }

    /** Sixty days after Easter, always a Thursday. */
    public static LocalDate corpusChristi(int year) {
        return sunday(year).plusDays(60);
    }

    /** Easter Monday: not observed in Brazil, but a bank holiday in the UK and much of Europe. */
    public static LocalDate mondayAfter(int year) {
        return sunday(year).plusDays(1);
    }
}
