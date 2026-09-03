package com.numeraire.boleto;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * The fator de vencimento: a boleto's due date squeezed into four digits.
 *
 * <p>It is a day count from 7 October 1997, and the four digits are all the barcode has room for.
 * Factor 1000 is 3 July 2000 and factor 9999 was 21 February 2025 -- and on 22 February 2025 it
 * went back to 1000 rather than to 0, because 0000 in that position means a boleto with no due date
 * at all.
 *
 * <p>That rollover already happened once, and it will happen again in 2049. It is worth stating what
 * it costs: <b>a factor no longer identifies a date</b>. The digits 1000 are 3 July 2000 and also
 * 22 February 2025, and nothing in the barcode distinguishes them. Every system reading a boleto has
 * to resolve the ambiguity from outside the code, and the rule used here -- and in the industry -- is
 * that a boleto is being read somewhere near its own due date, so the cycle is chosen as the one
 * nearest the reading date.
 *
 * <p>A system that hardcoded {@code date = epoch + factor} without the cycle silently read every
 * boleto issued after February 2025 as being due in the year 2000 -- which makes it overdue by
 * twenty-five years, and the interest calculated on it absurd.
 */
public record DueDateFactor(int value) {

    /** Day zero. Factor 1000, the first usable value, is 3 July 2000. */
    public static final LocalDate EPOCH = LocalDate.of(1997, 10, 7);

    /** The lowest factor that means a date. Below it, 0000 means "no due date". */
    public static final int MINIMUM = 1000;

    /** The highest the four digits can express. */
    public static final int MAXIMUM = 9999;

    /** How many days one cycle covers: 1000 through 9999 inclusive. */
    public static final int CYCLE = 9000;

    public DueDateFactor {
        if (value != 0 && (value < MINIMUM || value > MAXIMUM)) {
            throw new IllegalArgumentException(
                    "a due-date factor is 0 or between 1000 and 9999: " + value);
        }
    }

    /** A boleto with no stated due date, which is written as four zeros. */
    public static DueDateFactor none() {
        return new DueDateFactor(0);
    }

    /** The factor for a due date, wrapping through the cycles as the specification does. */
    public static DueDateFactor of(LocalDate dueDate) {
        long days = ChronoUnit.DAYS.between(EPOCH, dueDate);
        if (days < MINIMUM) {
            throw new IllegalArgumentException(
                    "a due date before 3 July 2000 has no factor: " + dueDate);
        }
        if (days <= MAXIMUM) {
            return new DueDateFactor((int) days);
        }
        return new DueDateFactor((int) ((days - MAXIMUM - 1) % CYCLE) + MINIMUM);
    }

    /**
     * The due date this factor means, resolved against the date the boleto is being read.
     *
     * <p>The reading date is a parameter and not a default, because it is the only thing that can
     * settle the ambiguity and hiding it makes the result depend on a clock nobody passed. The
     * candidate chosen is the one closest to the reading date, which is right for the overwhelming
     * majority of real boletos: they are paid in a window around their due date, not a decade away.
     *
     * <p>It is not right for all of them. A boleto twelve years overdue resolves to the wrong cycle,
     * and no rule reading only the barcode can do better -- the information is not there.
     */
    public LocalDate toDueDate(LocalDate readingDate) {
        if (value == 0) {
            throw new IllegalStateException("this boleto states no due date");
        }
        LocalDate best = null;
        long bestDistance = Long.MAX_VALUE;

        // The first cycle runs from the epoch; each later one starts 9000 days after the previous.
        for (long cycle = 0; cycle <= 6; cycle++) {
            LocalDate candidate = EPOCH.plusDays(value + cycle * CYCLE);
            long distance = Math.abs(ChronoUnit.DAYS.between(candidate, readingDate));
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    /** Whether this boleto states a due date at all. */
    public boolean hasDueDate() {
        return value != 0;
    }

    /** The four digits as they appear in the barcode. */
    public String digits() {
        return String.format("%04d", value);
    }

    @Override
    public String toString() {
        return digits();
    }
}
