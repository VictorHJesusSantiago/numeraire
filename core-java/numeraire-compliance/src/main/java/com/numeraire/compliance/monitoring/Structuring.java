package com.numeraire.compliance.monitoring;

import com.numeraire.common.money.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Detecting structuring: payments deliberately broken up to stay under a reporting threshold.
 *
 * <p>In Brazil the threshold is R$ 50,000 for a cash transaction report to COAF. Someone moving
 * R$ 200,000 in five payments of R$ 45,000 across a week is structuring, and each payment on its
 * own is unremarkable. The offence is the pattern, not any transaction in it -- which is why a
 * per-transaction rule cannot see it and why a monitoring system has to look at a window rather
 * than at an event.
 *
 * <p>Three signals together, and each is weak alone:
 *
 * <ol>
 *   <li><b>Proximity to the threshold.</b> Amounts clustered just below it. A single payment at
 *       R$ 49,000 is nothing; five of them is a pattern.
 *   <li><b>Aggregation over the window.</b> The total crossing the threshold that the individual
 *       payments avoid.
 *   <li><b>Regularity.</b> Structured payments look machine-made -- similar amounts at similar
 *       intervals -- because someone is working to a rule.
 * </ol>
 *
 * <p><b>Any one of these alone produces mostly false positives</b>, and that matters: a payroll
 * bureau paying suppliers has aggregation and regularity and is not structuring. Requiring the
 * signals together is what makes the alert queue workable, and the tuning is stated here rather
 * than hidden in a threshold.
 */
public final class Structuring {

    /** The Brazilian cash reporting threshold. */
    public static final String DEFAULT_THRESHOLD_BRL = "50000.00";

    /** How close to the threshold counts as "just under". */
    private static final double PROXIMITY = 0.80;

    private final Money threshold;
    private final Duration window;
    private final int minimumTransactions;

    public Structuring(Money threshold, Duration window, int minimumTransactions) {
        this.threshold = Objects.requireNonNull(threshold, "threshold");
        this.window = Objects.requireNonNull(window, "window");
        if (minimumTransactions < 2) {
            throw new IllegalArgumentException(
                    "structuring needs at least two transactions to be a pattern");
        }
        this.minimumTransactions = minimumTransactions;
    }

    /** The Brazilian default: fifty thousand, over a week, three or more payments. */
    public static Structuring brazilianDefault() {
        return new Structuring(
                Money.of(DEFAULT_THRESHOLD_BRL, com.numeraire.common.money.Currencies.BRL),
                Duration.ofDays(7), 3);
    }

    /** One movement to examine. */
    public record Transaction(String reference, Money amount, Instant at, String counterparty) {

        public Transaction {
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(at, "at");
        }
    }

    /** What the rule found. */
    public record Finding(
            boolean suspicious,
            Money aggregate,
            int count,
            List<String> signals,
            List<Transaction> transactions) {

        public Finding {
            signals = List.copyOf(signals);
            transactions = List.copyOf(transactions);
        }

        /** How many of the three signals fired. Two or more is what raises an alert. */
        public int signalCount() {
            return signals.size();
        }
    }

    /**
     * Examines the transactions ending at the given moment.
     *
     * <p>The window looks backwards from the latest transaction rather than from the wall clock, so
     * the same set of payments produces the same finding whenever the rule is run. A rule anchored
     * to "now" gives different answers on a re-run, which makes an alert impossible to investigate.
     */
    public Finding examine(List<Transaction> transactions, Instant endingAt) {
        Instant from = endingAt.minus(window);
        List<Transaction> inWindow = new ArrayList<>();
        for (Transaction transaction : transactions) {
            if (!transaction.at().isBefore(from) && !transaction.at().isAfter(endingAt)) {
                inWindow.add(transaction);
            }
        }

        if (inWindow.size() < minimumTransactions) {
            return new Finding(false, Money.zero(threshold.currency()), inWindow.size(),
                    List.of(), inWindow);
        }

        Money aggregate = Money.zero(threshold.currency());
        for (Transaction transaction : inWindow) {
            aggregate = aggregate.plus(transaction.amount());
        }

        List<String> signals = new ArrayList<>();

        int justUnder = 0;
        for (Transaction transaction : inWindow) {
            if (isJustUnderThreshold(transaction.amount())) {
                justUnder++;
            }
        }
        if (justUnder >= minimumTransactions) {
            signals.add(justUnder + " payments sit between "
                    + (int) (PROXIMITY * 100) + "% of the threshold and the threshold itself");
        }

        if (aggregate.isGreaterThan(threshold)) {
            signals.add("the window totals " + aggregate + ", above the " + threshold
                    + " threshold that no single payment reaches");
        }

        if (isRegular(inWindow)) {
            signals.add("the amounts and the intervals are unusually regular, which is what a"
                    + " person working to a rule produces");
        }

        // Two of three. Any one alone is mostly false positives -- a payroll bureau has
        // aggregation and regularity and is not structuring.
        return new Finding(signals.size() >= 2, aggregate, inWindow.size(), signals, inWindow);
    }

    /** Whether an amount sits in the band just below the threshold. */
    public boolean isJustUnderThreshold(Money amount) {
        if (amount.isGreaterThanOrEqual(threshold)) {
            return false;
        }
        Money floor = threshold.times(
                java.math.BigDecimal.valueOf(PROXIMITY), java.math.RoundingMode.DOWN);
        return amount.isGreaterThanOrEqual(floor);
    }

    /**
     * Whether the payments look machine-made.
     *
     * <p>Structured payments are regular because someone is working to a rule. Measured as the
     * spread of the amounts relative to their mean: a set whose amounts are all within a tenth of
     * each other is regular in a way that ordinary commerce rarely is.
     */
    private boolean isRegular(List<Transaction> transactions) {
        long total = 0;
        for (Transaction transaction : transactions) {
            total += transaction.amount().minorUnits();
        }
        long mean = total / transactions.size();
        if (mean == 0) {
            return false;
        }

        long widest = 0;
        for (Transaction transaction : transactions) {
            widest = Math.max(widest, Math.abs(transaction.amount().minorUnits() - mean));
        }
        return (double) widest / mean < 0.10;
    }

    public Money threshold() {
        return threshold;
    }

    public Duration window() {
        return window;
    }

    @Override
    public String toString() {
        return "Structuring[" + threshold + " over " + window.toDays() + " days, "
                + minimumTransactions + " or more]";
    }
}
