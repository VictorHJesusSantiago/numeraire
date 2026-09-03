package com.numeraire.common.time;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Which days a market settles on, and how to move a date that lands on one that does not.
 *
 * <p>Nearly every dated thing in a bank depends on this. Interest accrues on business days under
 * BUS/252; a TED submitted after the cut-off settles on the next one; a boleto due on a Sunday is
 * payable on the Monday; a loan instalment falling on Corpus Christi is not late when it arrives
 * the day after. Getting the calendar wrong does not throw -- it produces interest that is off by
 * a day's worth and instalments that drift, and both are found by a customer rather than a test.
 *
 * <p>Holidays are computed rather than tabulated, so the calendar does not expire. The Brazilian
 * set is built from the fixed national dates plus the four that move with Easter.
 */
public final class BusinessCalendar {

    private final String name;
    private final Set<LocalDate> holidays;
    private final Set<DayOfWeek> weekend;

    private BusinessCalendar(String name, Set<LocalDate> holidays, Set<DayOfWeek> weekend) {
        this.name = name;
        this.holidays = holidays;
        this.weekend = weekend;
    }

    // ------------------------------------------------------------------ construction

    /**
     * The Brazilian national banking calendar, covering the given years inclusive.
     *
     * <p>National holidays only. A municipal calendar -- the ninth of July in Sao Paulo, the
     * twentieth of January in Rio -- closes branches but does not close the SPB, so it belongs to
     * a branch calendar rather than to settlement.
     */
    public static BusinessCalendar brazil(int fromYear, int toYear) {
        Set<LocalDate> holidays = new HashSet<>();
        for (int year = fromYear; year <= toYear; year++) {
            holidays.add(LocalDate.of(year, 1, 1));    // Confraternizacao Universal
            holidays.add(LocalDate.of(year, 4, 21));   // Tiradentes
            holidays.add(LocalDate.of(year, 5, 1));    // Dia do Trabalho
            holidays.add(LocalDate.of(year, 9, 7));    // Independencia
            holidays.add(LocalDate.of(year, 10, 12));  // Nossa Senhora Aparecida
            holidays.add(LocalDate.of(year, 11, 2));   // Finados
            holidays.add(LocalDate.of(year, 11, 15));  // Proclamacao da Republica
            holidays.add(LocalDate.of(year, 12, 25));  // Natal

            // Consciencia Negra, national since the 2023 law; before that it was municipal and
            // banks in most of the country worked. Dating it from 2024 rather than applying it
            // backwards keeps historical interest calculations reproducible.
            if (year >= 2024) {
                holidays.add(LocalDate.of(year, 11, 20));
            }

            holidays.add(Easter.carnivalMonday(year));
            holidays.add(Easter.carnivalTuesday(year));
            holidays.add(Easter.goodFriday(year));
            holidays.add(Easter.corpusChristi(year));
        }
        return new BusinessCalendar("BR", holidays, weekendSaturdaySunday());
    }

    /** The TARGET2 calendar: what the euro settles on. */
    public static BusinessCalendar target2(int fromYear, int toYear) {
        Set<LocalDate> holidays = new HashSet<>();
        for (int year = fromYear; year <= toYear; year++) {
            holidays.add(LocalDate.of(year, 1, 1));
            holidays.add(Easter.goodFriday(year));
            holidays.add(Easter.mondayAfter(year));
            holidays.add(LocalDate.of(year, 5, 1));
            holidays.add(LocalDate.of(year, 12, 25));
            holidays.add(LocalDate.of(year, 12, 26));
        }
        return new BusinessCalendar("TARGET2", holidays, weekendSaturdaySunday());
    }

    /**
     * The US federal calendar used by Fedwire and ACH.
     *
     * <p>The observance rule matters: a federal holiday on a Saturday is observed the Friday
     * before and one on a Sunday the Monday after, so the fourth of July closes the system on the
     * third or the fifth depending on the year.
     */
    public static BusinessCalendar unitedStates(int fromYear, int toYear) {
        Set<LocalDate> holidays = new HashSet<>();
        for (int year = fromYear; year <= toYear; year++) {
            observed(holidays, LocalDate.of(year, 1, 1));
            holidays.add(nthWeekday(year, 1, DayOfWeek.MONDAY, 3));    // Martin Luther King
            holidays.add(nthWeekday(year, 2, DayOfWeek.MONDAY, 3));    // Presidents' Day
            holidays.add(lastWeekday(year, 5, DayOfWeek.MONDAY));      // Memorial Day
            observed(holidays, LocalDate.of(year, 6, 19));             // Juneteenth
            observed(holidays, LocalDate.of(year, 7, 4));
            holidays.add(nthWeekday(year, 9, DayOfWeek.MONDAY, 1));    // Labor Day
            holidays.add(nthWeekday(year, 10, DayOfWeek.MONDAY, 2));   // Columbus Day
            observed(holidays, LocalDate.of(year, 11, 11));            // Veterans Day
            holidays.add(nthWeekday(year, 11, DayOfWeek.THURSDAY, 4)); // Thanksgiving
            observed(holidays, LocalDate.of(year, 12, 25));
        }
        return new BusinessCalendar("US", holidays, weekendSaturdaySunday());
    }

    /** The England and Wales bank holiday calendar, for sterling settlement. */
    public static BusinessCalendar unitedKingdom(int fromYear, int toYear) {
        Set<LocalDate> holidays = new HashSet<>();
        for (int year = fromYear; year <= toYear; year++) {
            holidays.add(nextWeekdayOnOrAfter(LocalDate.of(year, 1, 1)));
            holidays.add(Easter.goodFriday(year));
            holidays.add(Easter.mondayAfter(year));
            holidays.add(nthWeekday(year, 5, DayOfWeek.MONDAY, 1));   // Early May
            holidays.add(lastWeekday(year, 5, DayOfWeek.MONDAY));     // Spring
            holidays.add(lastWeekday(year, 8, DayOfWeek.MONDAY));     // Summer
            holidays.add(nextWeekdayOnOrAfter(LocalDate.of(year, 12, 25)));
            holidays.add(nextWeekdayOnOrAfter(LocalDate.of(year, 12, 26)));
        }
        return new BusinessCalendar("UK", holidays, weekendSaturdaySunday());
    }

    /** Every weekday is a business day. For tests, and for markets that observe nothing. */
    public static BusinessCalendar weekdaysOnly() {
        return new BusinessCalendar("weekdays", Set.of(), weekendSaturdaySunday());
    }

    /**
     * The intersection of two calendars: a day is good only if it is good in both.
     *
     * <p>Cross-currency settlement needs this. A euro-against-dollar trade settles only when
     * TARGET2 and the US are both open, and a system that checks one of them books a settlement
     * date on which half the payment cannot move.
     */
    public BusinessCalendar and(BusinessCalendar other) {
        Set<LocalDate> combined = new HashSet<>(holidays);
        combined.addAll(other.holidays);
        Set<DayOfWeek> weekends = new LinkedHashSet<>(weekend);
        weekends.addAll(other.weekend);
        return new BusinessCalendar(name + "+" + other.name, combined, weekends);
    }

    /** Adds dates observed by one institution but not the market -- a branch closure, say. */
    public BusinessCalendar plus(LocalDate... extra) {
        Set<LocalDate> combined = new HashSet<>(holidays);
        Collections.addAll(combined, extra);
        return new BusinessCalendar(name, combined, weekend);
    }

    // ------------------------------------------------------------------ asking

    public String name() {
        return name;
    }

    public boolean isWeekend(LocalDate date) {
        return weekend.contains(date.getDayOfWeek());
    }

    public boolean isHoliday(LocalDate date) {
        return holidays.contains(date);
    }

    public boolean isBusinessDay(LocalDate date) {
        return !isWeekend(date) && !isHoliday(date);
    }

    // ------------------------------------------------------------------ moving

    /** The same day if it is a business day, otherwise the next one. */
    public LocalDate following(LocalDate date) {
        LocalDate moved = date;
        while (!isBusinessDay(moved)) {
            moved = moved.plusDays(1);
        }
        return moved;
    }

    /** The same day if it is a business day, otherwise the previous one. */
    public LocalDate preceding(LocalDate date) {
        LocalDate moved = date;
        while (!isBusinessDay(moved)) {
            moved = moved.minusDays(1);
        }
        return moved;
    }

    /**
     * Following, unless that crosses into the next month, in which case preceding.
     *
     * <p>The market convention for almost every interest period, and the reason is that a period
     * ending on the thirty-first must not roll into the first: the next period would then start
     * before the previous one ended, and the accrual is counted twice.
     */
    public LocalDate modifiedFollowing(LocalDate date) {
        LocalDate moved = following(date);
        return moved.getMonth() == date.getMonth() ? moved : preceding(date);
    }

    public LocalDate modifiedPreceding(LocalDate date) {
        LocalDate moved = preceding(date);
        return moved.getMonth() == date.getMonth() ? moved : following(date);
    }

    /** The next business day strictly after the given date. */
    public LocalDate nextBusinessDay(LocalDate date) {
        return following(date.plusDays(1));
    }

    public LocalDate previousBusinessDay(LocalDate date) {
        return preceding(date.minusDays(1));
    }

    /** That many business days forward, or backward for a negative count. */
    public LocalDate shift(LocalDate date, int businessDays) {
        LocalDate moved = date;
        int step = Integer.signum(businessDays);
        for (int i = 0; i < Math.abs(businessDays); i++) {
            moved = step > 0 ? nextBusinessDay(moved) : previousBusinessDay(moved);
        }
        return moved;
    }

    /**
     * Business days in the half-open interval: the start counts, the end does not.
     *
     * <p>Half-open because that is what an accrual is. Interest runs from the start date up to but
     * not including the maturity, and counting both ends charges one extra day -- which on a
     * hundred-million-real position is a real amount of money.
     */
    public int businessDaysBetween(LocalDate start, LocalDate endExclusive) {
        if (endExclusive.isBefore(start)) {
            return -businessDaysBetween(endExclusive, start);
        }
        int count = 0;
        for (LocalDate date = start; date.isBefore(endExclusive); date = date.plusDays(1)) {
            if (isBusinessDay(date)) {
                count++;
            }
        }
        return count;
    }

    // ------------------------------------------------------------------ helpers

    private static Set<DayOfWeek> weekendSaturdaySunday() {
        return Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
    }

    /** Adds a US federal holiday under the Saturday-back, Sunday-forward observance rule. */
    private static void observed(Set<LocalDate> holidays, LocalDate date) {
        if (date.getDayOfWeek() == DayOfWeek.SATURDAY) {
            holidays.add(date.minusDays(1));
        } else if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            holidays.add(date.plusDays(1));
        } else {
            holidays.add(date);
        }
    }

    /** The UK rule: a holiday on a weekend moves forward to the next weekday. */
    private static LocalDate nextWeekdayOnOrAfter(LocalDate date) {
        LocalDate moved = date;
        while (moved.getDayOfWeek() == DayOfWeek.SATURDAY
                || moved.getDayOfWeek() == DayOfWeek.SUNDAY) {
            moved = moved.plusDays(1);
        }
        return moved;
    }

    private static LocalDate nthWeekday(int year, int month, DayOfWeek day, int nth) {
        LocalDate date = LocalDate.of(year, month, 1);
        while (date.getDayOfWeek() != day) {
            date = date.plusDays(1);
        }
        return date.plusWeeks(nth - 1L);
    }

    private static LocalDate lastWeekday(int year, int month, DayOfWeek day) {
        LocalDate date = LocalDate.of(year, month, 1).plusMonths(1).minusDays(1);
        while (date.getDayOfWeek() != day) {
            date = date.minusDays(1);
        }
        return date;
    }

    @Override
    public String toString() {
        return "BusinessCalendar[" + name + "]";
    }
}
