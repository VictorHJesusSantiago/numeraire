package com.numeraire.ach;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Same Day ACH: three windows a day, a per-entry limit, and a surcharge.
 *
 * <p>"Same day" is conditional and the condition is the clock. There are three submission deadlines,
 * each with its own settlement time, and an entry that misses the last one settles the next
 * banking day like any other ACH — so a product promising same-day settlement without saying "if
 * submitted before 16:45 Eastern" is promising something it cannot deliver after lunch on the west
 * coast.
 *
 * <p>The windows:
 *
 * <pre>
 *   submit by 10:30 ET  settles 13:00 ET
 *   submit by 14:45 ET  settles 17:00 ET
 *   submit by 16:45 ET  settles at the end of the processing day
 * </pre>
 *
 * <p>Two other rules matter commercially:
 *
 * <ul>
 *   <li><b>A per-entry limit of one million dollars.</b> An entry above it is not delayed to the
 *       next day, it is rejected — so a payroll containing one large payment fails as a file
 *       rather than settling the small ones.
 *   <li><b>A surcharge per entry</b>, paid by the originator to the receiving institution. It is
 *       small and it is per entry, so a same-day payroll of ten thousand employees costs
 *       meaningfully more than a next-day one. That is the trade, and a system that hides it
 *       surprises the customer on the invoice.
 * </ul>
 */
public record SameDay(Window window) {

    /** The per-entry ceiling. Above it, an entry is rejected rather than delayed. */
    public static final long ENTRY_LIMIT_MINOR_UNITS = 1_000_000_00L;

    /** The three submission deadlines and what they settle at. */
    public enum Window {
        FIRST(LocalTime.of(10, 30), LocalTime.of(13, 0)),
        SECOND(LocalTime.of(14, 45), LocalTime.of(17, 0)),
        THIRD(LocalTime.of(16, 45), LocalTime.of(18, 0));

        private final LocalTime deadline;
        private final LocalTime settlement;

        Window(LocalTime deadline, LocalTime settlement) {
            this.deadline = deadline;
            this.settlement = settlement;
        }

        public LocalTime deadline() {
            return deadline;
        }

        public LocalTime settlement() {
            return settlement;
        }
    }

    public SameDay {
        Objects.requireNonNull(window, "window");
    }

    /**
     * The window an entry submitted at this time falls into.
     *
     * <p>Empty after the last deadline, which is the case a product description usually omits: the
     * entry settles the next banking day like any other ACH.
     */
    public static Optional<Window> windowFor(LocalTime submittedAt) {
        for (Window window : Window.values()) {
            if (!submittedAt.isAfter(window.deadline())) {
                return Optional.of(window);
            }
        }
        return Optional.empty();
    }

    /** Whether an entry submitted at this time settles today at all. */
    public static boolean settlesToday(LocalTime submittedAt) {
        return windowFor(submittedAt).isPresent();
    }

    /** When it settles, if it settles today. */
    public static Optional<LocalTime> settlementTime(LocalTime submittedAt) {
        return windowFor(submittedAt).map(Window::settlement);
    }

    /** What the originator is told when the entry has missed every window. */
    public static String nextDayReason(LocalTime submittedAt) {
        return "submitted at " + submittedAt + ", after the last same-day deadline of "
                + Window.THIRD.deadline() + "; it settles the next banking day like any other ACH";
    }

    /**
     * Whether an entry is eligible.
     *
     * <p>Above the limit it is rejected rather than delayed, so a payroll containing one large
     * payment fails as a file rather than settling the small ones — which is worth knowing before
     * the file is built.
     */
    public static Eligibility eligibility(Money amount, LocalTime submittedAt) {
        if (!amount.currency().equals(Currencies.USD)) {
            return new Eligibility(false, "ACH settles in dollars");
        }
        if (amount.minorUnits() > ENTRY_LIMIT_MINOR_UNITS) {
            return new Eligibility(false, "an entry of " + amount
                    + " is above the same-day limit of "
                    + Money.ofMinor(ENTRY_LIMIT_MINOR_UNITS, Currencies.USD)
                    + "; it is rejected rather than delayed, and the whole file fails with it");
        }
        if (!settlesToday(submittedAt)) {
            return new Eligibility(false, nextDayReason(submittedAt));
        }
        return new Eligibility(true, null);
    }

    /** Whether an entry can go same-day, and why not when it cannot. */
    public record Eligibility(boolean eligible, String reason) {

        public boolean isRefused() {
            return !eligible;
        }
    }

    /**
     * What the same-day service costs, over a next-day file.
     *
     * <p>Per entry. A same-day payroll of ten thousand employees costs meaningfully more than a
     * next-day one, and a system that hides it surprises the customer on the invoice.
     */
    public static Money surcharge(int entryCount, Money perEntryFee) {
        if (entryCount < 0) {
            throw new IllegalArgumentException("a file has a non-negative number of entries");
        }
        return perEntryFee.times(entryCount);
    }

    @Override
    public String toString() {
        return "SameDay[" + window + ", submit by " + window.deadline()
                + ", settles " + window.settlement() + "]";
    }
}
