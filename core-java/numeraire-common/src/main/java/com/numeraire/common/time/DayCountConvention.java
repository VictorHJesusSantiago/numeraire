package com.numeraire.common.time;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * How much of a year lies between two dates.
 *
 * <p>There is no single answer, which is the entire point. A year is 360 days to a money-market
 * desk, 365 to a sterling one, the actual number of days to a bond, and 252 business days to
 * anything priced off the Brazilian CDI. Each convention is a term of the contract, not a detail of
 * the arithmetic: the same rate over the same period pays materially different interest under
 * ACT/360 than under ACT/365, and the difference on a large notional is the sort of thing that ends
 * up in a dispute.
 *
 * <p>So the convention travels with the instrument and is never defaulted.
 */
public interface DayCountConvention {

    /** The name the market uses, which is the name that appears in the term sheet. */
    String name();

    /** The fraction of a year between the two dates, start inclusive and end exclusive. */
    BigDecimal yearFraction(LocalDate start, LocalDate endExclusive);

    /** The day count itself, in whatever unit the convention counts in. */
    long days(LocalDate start, LocalDate endExclusive);

    /** Whether the convention needs a calendar -- true only for the business-day conventions. */
    default boolean needsCalendar() {
        return false;
    }
}
