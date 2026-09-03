package com.numeraire.common.time;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CalendarTest {

    @Nested
    class EasterComputus {

        @Test
        @DisplayName("matches the published dates across four centuries")
        void matchesPublishedDates() {
            assertEquals(LocalDate.of(1900, 4, 15), Easter.sunday(1900));
            assertEquals(LocalDate.of(2000, 4, 23), Easter.sunday(2000));
            assertEquals(LocalDate.of(2024, 3, 31), Easter.sunday(2024));
            assertEquals(LocalDate.of(2025, 4, 20), Easter.sunday(2025));
            assertEquals(LocalDate.of(2026, 4, 5), Easter.sunday(2026));
            assertEquals(LocalDate.of(2027, 3, 28), Easter.sunday(2027));
            assertEquals(LocalDate.of(2038, 4, 25), Easter.sunday(2038));
        }

        @Test
        @DisplayName("Easter is always a Sunday, for a thousand years")
        void alwaysFallsOnSunday() {
            // Cheap, and it catches the off-by-one that a hand-transcribed computus produces.
            for (int year = 1583; year <= 2600; year++) {
                assertEquals(java.time.DayOfWeek.SUNDAY, Easter.sunday(year).getDayOfWeek(),
                        "Easter " + year);
            }
        }

        @Test
        @DisplayName("the Brazilian moveable holidays fall where the calendar says")
        void derivesBrazilianHolidays() {
            // 2025: Easter on 20 April, so Carnival is 3 and 4 March, Good Friday 18 April and
            // Corpus Christi 19 June.
            assertEquals(LocalDate.of(2025, 3, 3), Easter.carnivalMonday(2025));
            assertEquals(LocalDate.of(2025, 3, 4), Easter.carnivalTuesday(2025));
            assertEquals(LocalDate.of(2025, 3, 5), Easter.ashWednesday(2025));
            assertEquals(LocalDate.of(2025, 4, 18), Easter.goodFriday(2025));
            assertEquals(LocalDate.of(2025, 6, 19), Easter.corpusChristi(2025));

            assertEquals(LocalDate.of(2026, 2, 16), Easter.carnivalMonday(2026));
            assertEquals(LocalDate.of(2026, 2, 17), Easter.carnivalTuesday(2026));
            assertEquals(LocalDate.of(2026, 4, 3), Easter.goodFriday(2026));
            assertEquals(LocalDate.of(2026, 6, 4), Easter.corpusChristi(2026));
        }

        @Test
        @DisplayName("Corpus Christi is always a Thursday and Carnival always a Tuesday")
        void weekdaysAreFixed() {
            for (int year = 2000; year <= 2100; year++) {
                assertEquals(java.time.DayOfWeek.THURSDAY, Easter.corpusChristi(year).getDayOfWeek());
                assertEquals(java.time.DayOfWeek.TUESDAY, Easter.carnivalTuesday(year).getDayOfWeek());
                assertEquals(java.time.DayOfWeek.FRIDAY, Easter.goodFriday(year).getDayOfWeek());
            }
        }
    }

    @Nested
    class BrazilianCalendar {

        private final BusinessCalendar brazil = BusinessCalendar.brazil(2024, 2027);

        @Test
        @DisplayName("the moveable holidays are not business days")
        void closesOnMoveableHolidays() {
            assertFalse(brazil.isBusinessDay(LocalDate.of(2025, 3, 4)), "Carnival Tuesday");
            assertFalse(brazil.isBusinessDay(LocalDate.of(2025, 4, 18)), "Good Friday");
            assertFalse(brazil.isBusinessDay(LocalDate.of(2025, 6, 19)), "Corpus Christi");
            assertTrue(brazil.isBusinessDay(LocalDate.of(2025, 3, 5)),
                    "Ash Wednesday is a half day, not a holiday");
        }

        @Test
        @DisplayName("the fixed national holidays are not business days")
        void closesOnFixedHolidays() {
            assertFalse(brazil.isBusinessDay(LocalDate.of(2025, 4, 21)), "Tiradentes");
            assertFalse(brazil.isBusinessDay(LocalDate.of(2025, 5, 1)), "Dia do Trabalho");
            assertFalse(brazil.isBusinessDay(LocalDate.of(2025, 9, 7)), "Independencia");
            assertFalse(brazil.isBusinessDay(LocalDate.of(2025, 12, 25)), "Natal");
        }

        @Test
        @DisplayName("Consciencia Negra is national from 2024 and not before")
        void appliesTheNewHolidayFromItsYear() {
            // Applying it backwards would silently change historical interest calculations, which
            // must stay reproducible against what was actually paid.
            assertFalse(brazil.isBusinessDay(LocalDate.of(2024, 11, 20)));
            assertFalse(brazil.isBusinessDay(LocalDate.of(2025, 11, 20)));

            BusinessCalendar older = BusinessCalendar.brazil(2019, 2019);
            assertTrue(older.isBusinessDay(LocalDate.of(2019, 11, 20)),
                    "it was municipal then, and the SPB settled");
        }

        @Test
        @DisplayName("a date is moved forward, backward, or forward-unless-it-changes-month")
        void movesDates() {
            LocalDate carnivalTuesday = LocalDate.of(2025, 3, 4);
            assertEquals(LocalDate.of(2025, 3, 5), brazil.following(carnivalTuesday));
            // Not the Monday: that is Carnival too, so it falls back through the weekend to the
            // Friday before.
            assertEquals(LocalDate.of(2025, 2, 28), brazil.preceding(carnivalTuesday));

            // The last day of May 2025 is a Saturday; following would cross into June, so the
            // modified rule goes back to the Friday instead. Rolling forward would make the next
            // interest period start before this one ended.
            LocalDate lastOfMay = LocalDate.of(2025, 5, 31);
            assertEquals(LocalDate.of(2025, 6, 2), brazil.following(lastOfMay));
            assertEquals(LocalDate.of(2025, 5, 30), brazil.modifiedFollowing(lastOfMay));
        }

        @Test
        @DisplayName("shifting by business days skips holidays and weekends")
        void shiftsByBusinessDays() {
            // From Friday 28 February 2025, three business days lands on Friday 7 March: the
            // Monday and Tuesday are Carnival, so the three days are the 5th, 6th and 7th.
            assertEquals(LocalDate.of(2025, 3, 7), brazil.shift(LocalDate.of(2025, 2, 28), 3));
            assertEquals(LocalDate.of(2025, 2, 28), brazil.shift(LocalDate.of(2025, 3, 7), -3));
        }

        @Test
        @DisplayName("the count is half open: the start counts and the end does not")
        void countsHalfOpen() {
            // Counting both ends charges one extra day of interest on every period.
            LocalDate monday = LocalDate.of(2025, 1, 6);
            LocalDate nextMonday = LocalDate.of(2025, 1, 13);
            assertEquals(5, brazil.businessDaysBetween(monday, nextMonday));
            assertEquals(0, brazil.businessDaysBetween(monday, monday));
            assertEquals(-5, brazil.businessDaysBetween(nextMonday, monday));
        }
    }

    @Nested
    class ForeignCalendars {

        @Test
        @DisplayName("a US federal holiday on a weekend is observed on the nearest weekday")
        void observesUnitedStatesRule() {
            BusinessCalendar us = BusinessCalendar.unitedStates(2020, 2027);

            // 4 July 2026 is a Saturday, so the observance is Friday the third.
            assertFalse(us.isBusinessDay(LocalDate.of(2026, 7, 3)));
            // 4 July 2027 is a Sunday, so it moves to Monday the fifth.
            assertFalse(us.isBusinessDay(LocalDate.of(2027, 7, 5)));
            // 4 July 2025 is a Friday and needs no adjustment.
            assertFalse(us.isBusinessDay(LocalDate.of(2025, 7, 4)));
        }

        @Test
        @DisplayName("TARGET2 observes Easter Monday, which Brazil does not")
        void target2DiffersFromBrazil() {
            BusinessCalendar euro = BusinessCalendar.target2(2025, 2025);
            BusinessCalendar brazil = BusinessCalendar.brazil(2025, 2025);

            LocalDate easterMonday = LocalDate.of(2025, 4, 21);
            assertFalse(euro.isBusinessDay(easterMonday));
            assertFalse(brazil.isBusinessDay(easterMonday), "in Brazil it is Tiradentes, by chance");

            LocalDate carnival = LocalDate.of(2025, 3, 4);
            assertTrue(euro.isBusinessDay(carnival), "the euro settles through Carnival");
            assertFalse(brazil.isBusinessDay(carnival));
        }

        @Test
        @DisplayName("cross-currency settlement needs both calendars open")
        void intersectsCalendars() {
            // A euro-against-real payment can only settle when both sides can move.
            BusinessCalendar both = BusinessCalendar.brazil(2025, 2025)
                    .and(BusinessCalendar.target2(2025, 2025));

            assertFalse(both.isBusinessDay(LocalDate.of(2025, 3, 4)), "closed in Brazil");
            assertFalse(both.isBusinessDay(LocalDate.of(2025, 12, 26)), "closed in the euro area");
            assertTrue(both.isBusinessDay(LocalDate.of(2025, 3, 5)));
        }
    }

    @Nested
    class DayCounts {

        private final LocalDate start = LocalDate.of(2025, 1, 15);
        private final LocalDate end = LocalDate.of(2025, 3, 31);

        @Test
        @DisplayName("the US and European thirty-day rules differ by a day here")
        void thirtyDayConventionsDiffer() {
            // 30/360 adjusts an end date on the 31st only when the start was the 30th or 31st.
            // 30E/360 always adjusts it. The same period, one day apart.
            assertEquals(76L, Thirty360.INSTANCE.days(start, end));
            assertEquals(75L, ThirtyE360.INSTANCE.days(start, end));
        }

        @Test
        @DisplayName("30/360 makes every month thirty days and every year 360")
        void thirtyDayMonthsAreUniform() {
            assertEquals(30L, Thirty360.INSTANCE.days(
                    LocalDate.of(2025, 2, 1), LocalDate.of(2025, 3, 1)),
                    "February counts thirty, which is the point of the convention");
            assertEquals(360L, Thirty360.INSTANCE.days(
                    LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1)));
            assertEquals(180L, Thirty360.INSTANCE.days(
                    LocalDate.of(2025, 1, 1), LocalDate.of(2025, 7, 1)),
                    "a semi-annual coupon is exactly half a year, whichever months it spans");
        }

        @Test
        @DisplayName("ACT/360 pays more over a full year than the quoted rate")
        void actual360OverAYear() {
            BigDecimal fraction = Actual360.INSTANCE.yearFraction(
                    LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1));
            assertEquals(0, fraction.compareTo(new BigDecimal("365").divide(
                    new BigDecimal("360"), java.math.MathContext.DECIMAL64)));
            assertTrue(fraction.compareTo(BigDecimal.ONE) > 0, "365/360 is more than one year");
        }

        @Test
        @DisplayName("ACT/ACT splits a period at the year boundary and divides each part by its own year")
        void actualActualSplitsAtTheBoundary() {
            // 2024 is a leap year and 2025 is not. Sixteen days in December 2024 over 366, plus
            // fifteen days in January 2025 over 365. Dividing the whole 31 days by one number is
            // the mistake this guards against.
            BigDecimal fraction = ActualActualIsda.INSTANCE.yearFraction(
                    LocalDate.of(2024, 12, 16), LocalDate.of(2025, 1, 16));

            BigDecimal expected = new BigDecimal("16")
                    .divide(new BigDecimal("366"), java.math.MathContext.DECIMAL64)
                    .add(new BigDecimal("15")
                            .divide(new BigDecimal("365"), java.math.MathContext.DECIMAL64));
            assertEquals(0, fraction.compareTo(expected));

            BigDecimal naive = new BigDecimal("31")
                    .divide(new BigDecimal("365"), java.math.MathContext.DECIMAL64);
            assertTrue(fraction.compareTo(naive) != 0, "the naive single divisor is a different number");
        }

        @Test
        @DisplayName("a full leap year is exactly one year under ACT/ACT and more under ACT/365F")
        void leapYearsUnderEachConvention() {
            LocalDate from = LocalDate.of(2024, 1, 1);
            LocalDate to = LocalDate.of(2025, 1, 1);

            assertEquals(0, ActualActualIsda.INSTANCE.yearFraction(from, to)
                    .compareTo(BigDecimal.ONE), "366 over 366");
            assertTrue(Actual365Fixed.INSTANCE.yearFraction(from, to)
                    .compareTo(BigDecimal.ONE) > 0, "366 over a fixed 365");
        }

        @Test
        @DisplayName("BUS/252 counts business days, so a Carnival week is shorter")
        void business252CountsBusinessDays() {
            Business252 convention = Business252.brazil(2025, 2025);

            // Monday 3 March to Monday 10 March 2025: five weekdays, of which Monday and Tuesday
            // are Carnival. Three business days, not five and not seven.
            assertEquals(3L, convention.days(LocalDate.of(2025, 3, 3), LocalDate.of(2025, 3, 10)));
            assertTrue(convention.needsCalendar());

            assertEquals(0, convention.yearFraction(
                    LocalDate.of(2025, 3, 3), LocalDate.of(2025, 3, 10))
                    .compareTo(new BigDecimal("3").divide(
                            new BigDecimal("252"), java.math.MathContext.DECIMAL128)));
        }

        @Test
        @DisplayName("the 252 divisor is a convention, and the actual count varies by year")
        void theDivisorIsFixedNotActual() {
            // A full year does not accrue exactly the quoted rate, because the real number of
            // business days is not 252. It happens to be exactly 252 in 2025 and is not in any of
            // the years around it -- 253 in 2024, 249 in 2026 -- which is precisely why the
            // divisor is fixed by convention rather than counted.
            Business252 convention = Business252.brazil(2024, 2027);

            assertEquals(253L, convention.days(LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 1)));
            assertEquals(252L, convention.days(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1)));
            assertEquals(249L, convention.days(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)));

            assertTrue(convention.yearFraction(
                    LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 1))
                    .compareTo(BigDecimal.ONE) > 0, "2024 accrues more than the quoted rate");
            assertTrue(convention.yearFraction(
                    LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1))
                    .compareTo(BigDecimal.ONE) < 0, "2026 accrues less");
        }
    }
}
