package com.numeraire.compliance.monitoring;

import com.numeraire.common.money.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Velocity rules: how much, how often, and to how many.
 *
 * <p>These are the rules that catch an account that has been taken over. A compromised account
 * behaves differently from its owner -- more payments, to new recipients, at unusual hours, in
 * amounts near the limit -- and each of those is measurable against the account's own history
 * rather than against a fixed threshold.
 *
 * <p><b>Against its own history is the important part.</b> A rule saying "alert above ten thousand
 * a day" is wrong for both a pensioner and a wholesaler: it never fires for the first and always
 * fires for the second. A rule saying "alert at five times this account's own median" adapts, and
 * it is the only kind that works across a real customer base.
 *
 * <p>The pass-through pattern is separate and worth its own detection: money arriving and leaving
 * within hours, in similar amounts, leaving almost nothing behind. It is what a mule account looks
 * like, and it is invisible to any rule that looks only at outbound volume.
 */
public final class Velocity {

    private final Duration window;

    public Velocity(Duration window) {
        this.window = Objects.requireNonNull(window, "window");
    }

    public static Velocity daily() {
        return new Velocity(Duration.ofDays(1));
    }

    public static Velocity hourly() {
        return new Velocity(Duration.ofHours(1));
    }

    /** One movement, in or out. */
    public record Movement(String reference, Money amount, Instant at, boolean outbound,
            String counterparty) {

        public Movement {
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(at, "at");
        }
    }

    /** What the window looked like. */
    public record Profile(
            int count,
            Money total,
            Money largest,
            int distinctCounterparties,
            int newCounterparties) {
    }

    /** Summarises the movements in the window ending at the given moment. */
    public Profile profile(
            List<Movement> movements, Instant endingAt, List<String> knownCounterparties) {
        Instant from = endingAt.minus(window);
        Map<String, Integer> counterparties = new LinkedHashMap<>();

        int count = 0;
        Money total = null;
        Money largest = null;

        for (Movement movement : movements) {
            if (movement.at().isBefore(from) || movement.at().isAfter(endingAt)) {
                continue;
            }
            if (!movement.outbound()) {
                continue;
            }
            count++;
            total = total == null ? movement.amount() : total.plus(movement.amount());
            largest = largest == null || movement.amount().isGreaterThan(largest)
                    ? movement.amount()
                    : largest;
            if (movement.counterparty() != null) {
                counterparties.merge(movement.counterparty(), 1, Integer::sum);
            }
        }

        int fresh = 0;
        for (String counterparty : counterparties.keySet()) {
            if (!knownCounterparties.contains(counterparty)) {
                fresh++;
            }
        }

        Money zero = movements.isEmpty()
                ? Money.of("0", com.numeraire.common.money.Currencies.BRL)
                : Money.zero(movements.get(0).amount().currency());

        return new Profile(count, total == null ? zero : total,
                largest == null ? zero : largest, counterparties.size(), fresh);
    }

    /**
     * Whether the window departs from the account's own usual behaviour.
     *
     * <p>The multiple is against the account's own median, not against a fixed amount. A rule with
     * a fixed threshold never fires for a pensioner and always fires for a wholesaler.
     *
     * @param usualDailyTotal the account's own median for a window of this length
     * @param multiple how many times the usual counts as unusual
     */
    public List<String> anomalies(Profile profile, Money usualDailyTotal, int multiple) {
        List<String> anomalies = new ArrayList<>();

        if (usualDailyTotal.isPositive()
                && profile.total().isGreaterThan(usualDailyTotal.times(multiple))) {
            anomalies.add("the window totals " + profile.total() + ", more than " + multiple
                    + " times this account's usual " + usualDailyTotal);
        }
        if (profile.newCounterparties() >= 3 && profile.newCounterparties() == profile
                .distinctCounterparties()) {
            anomalies.add("every one of the " + profile.distinctCounterparties()
                    + " recipients is new to this account");
        }
        return anomalies;
    }

    /**
     * Whether money is passing straight through: in and out quickly, leaving little behind.
     *
     * <p>What a mule account looks like, and invisible to any rule that watches only outbound
     * volume. The signal is the ratio of what left to what arrived, over a short window.
     *
     * @param maximumHeld how long money may sit before this stops looking like pass-through
     */
    public boolean looksLikePassThrough(
            List<Movement> movements, Instant endingAt, Duration maximumHeld) {
        Instant from = endingAt.minus(window);
        Money in = null;
        Money out = null;
        Instant firstIn = null;
        Instant lastOut = null;

        for (Movement movement : movements) {
            if (movement.at().isBefore(from) || movement.at().isAfter(endingAt)) {
                continue;
            }
            if (movement.outbound()) {
                out = out == null ? movement.amount() : out.plus(movement.amount());
                lastOut = movement.at();
            } else {
                in = in == null ? movement.amount() : in.plus(movement.amount());
                if (firstIn == null) {
                    firstIn = movement.at();
                }
            }
        }

        if (in == null || out == null || firstIn == null || lastOut == null) {
            return false;
        }
        if (lastOut.isBefore(firstIn)) {
            // Money that left before it arrived is the account's own, not something passing
            // through.
            return false;
        }
        if (Duration.between(firstIn, lastOut).compareTo(maximumHeld) > 0) {
            return false;
        }

        // Ninety percent or more of what arrived left again.
        return out.isGreaterThanOrEqual(
                in.times(java.math.BigDecimal.valueOf(0.90), java.math.RoundingMode.DOWN));
    }

    public Duration window() {
        return window;
    }
}
