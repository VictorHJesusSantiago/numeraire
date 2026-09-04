package com.numeraire.treasury;

import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The liquidity ladder: what the bank owes and is owed, arranged by when.
 *
 * <p>A bank is solvent if its assets exceed its liabilities and liquid if it can pay what falls due
 * when it falls due, and those are different conditions. Every bank in the world is structurally
 * illiquid on purpose: it funds thirty-year mortgages with deposits repayable on demand, and that
 * maturity transformation is the business. The ladder measures how far the transformation has been
 * taken.
 *
 * <p>The number that matters is the <b>cumulative</b> gap, not the gap in any one bucket. A bank
 * with a large negative gap in the overnight bucket and a large positive one at three months is not
 * fine on average -- it has to survive the overnight bucket to reach the three-month one. Reporting
 * the buckets without the running total is the presentational error that makes a ladder look
 * reassuring.
 *
 * <p>Behavioural maturity, not contractual: a demand deposit is repayable today by contract and in
 * practice most of it stays for years, while an undrawn overdraft is drawn precisely when the
 * customer is in trouble. A ladder built on contractual dates alone shows a bank about to fail
 * every single day, which is why nobody would act on it.
 */
public final class LiquidityLadder {

    private final CurrencyUnit currency;
    private final LocalDate asOf;
    private final Map<Bucket, List<Position>> positions = new LinkedHashMap<>();

    /** The time bands a ladder is reported in. */
    public enum Bucket {
        OVERNIGHT(1, "overnight"),
        UP_TO_WEEK(7, "up to 7 days"),
        UP_TO_MONTH(30, "8 to 30 days"),
        UP_TO_THREE_MONTHS(90, "1 to 3 months"),
        UP_TO_SIX_MONTHS(180, "3 to 6 months"),
        UP_TO_YEAR(365, "6 to 12 months"),
        BEYOND_YEAR(Integer.MAX_VALUE, "over a year");

        private final int upToDays;
        private final String label;

        Bucket(int upToDays, String label) {
            this.upToDays = upToDays;
            this.label = label;
        }

        public int upToDays() {
            return upToDays;
        }

        public String label() {
            return label;
        }

        public static Bucket of(long days) {
            for (Bucket bucket : values()) {
                if (days <= bucket.upToDays) {
                    return bucket;
                }
            }
            return BEYOND_YEAR;
        }
    }

    /** One cash flow, in or out, at a date. */
    public record Position(String description, Money amount, LocalDate date, boolean inflow) {

        public Position {
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(date, "date");
            if (!amount.isPositive()) {
                throw new IllegalArgumentException(
                        "a ladder position is a positive amount and the direction is a flag");
            }
        }

        public Money signed() {
            return inflow ? amount : amount.negated();
        }
    }

    public LiquidityLadder(CurrencyUnit currency, LocalDate asOf) {
        this.currency = Objects.requireNonNull(currency, "currency");
        this.asOf = Objects.requireNonNull(asOf, "asOf");
        for (Bucket bucket : Bucket.values()) {
            positions.put(bucket, new ArrayList<>());
        }
    }

    /** Money coming in: a loan repayment, a maturing security. */
    public LiquidityLadder inflow(String description, Money amount, LocalDate date) {
        return add(new Position(description, amount, date, true));
    }

    /** Money going out: a maturing deposit, a borrowing to repay. */
    public LiquidityLadder outflow(String description, Money amount, LocalDate date) {
        return add(new Position(description, amount, date, false));
    }

    /**
     * A demand deposit, placed at its behavioural maturity rather than its contractual one.
     *
     * <p>Contractually repayable today; in practice a stable core stays for years. The split is the
     * treasury's own model and the caller states it, because a ladder built on contractual dates
     * alone shows a bank about to fail every day.
     *
     * @param volatileShare the fraction assumed to leave within a month
     */
    public LiquidityLadder demandDeposits(
            String description, Money balance, java.math.BigDecimal volatileShare) {
        Money leaving = balance.times(volatileShare, java.math.RoundingMode.CEILING);
        Money staying = balance.minus(leaving);

        add(new Position(description + " (volatile)", leaving, asOf.plusDays(30), false));
        if (staying.isPositive()) {
            add(new Position(description + " (core)", staying, asOf.plusYears(2), false));
        }
        return this;
    }

    private LiquidityLadder add(Position position) {
        long days = ChronoUnit.DAYS.between(asOf, position.date());
        positions.get(Bucket.of(Math.max(0, days))).add(position);
        return this;
    }

    // ------------------------------------------------------------------ the gaps

    /** The net position in one bucket, taken alone. */
    public Money gap(Bucket bucket) {
        Money total = Money.zero(currency);
        for (Position position : positions.get(bucket)) {
            total = total.plus(position.signed());
        }
        return total;
    }

    /**
     * The gap up to and including a bucket.
     *
     * <p>The number that matters. A bank with a large negative overnight gap and a large positive
     * three-month one is not fine on average: it has to survive the overnight bucket to reach the
     * three-month one.
     */
    public Money cumulativeGap(Bucket upTo) {
        Money total = Money.zero(currency);
        for (Bucket bucket : Bucket.values()) {
            total = total.plus(gap(bucket));
            if (bucket == upTo) {
                break;
            }
        }
        return total;
    }

    /** Every cumulative gap, in order. */
    public Map<Bucket, Money> cumulativeGaps() {
        Map<Bucket, Money> gaps = new LinkedHashMap<>();
        Money running = Money.zero(currency);
        for (Bucket bucket : Bucket.values()) {
            running = running.plus(gap(bucket));
            gaps.put(bucket, running);
        }
        return gaps;
    }

    /** The first bucket where the cumulative gap turns negative, if any. */
    public java.util.Optional<Bucket> firstShortfall() {
        Money running = Money.zero(currency);
        for (Bucket bucket : Bucket.values()) {
            running = running.plus(gap(bucket));
            if (running.isNegative()) {
                return java.util.Optional.of(bucket);
            }
        }
        return java.util.Optional.empty();
    }

    /** How much the bank would have to raise to close the worst cumulative shortfall. */
    public Money worstShortfall() {
        Money worst = Money.zero(currency);
        for (Money gap : cumulativeGaps().values()) {
            if (gap.isLessThan(worst)) {
                worst = gap;
            }
        }
        return worst.negated();
    }

    /** Whether the ladder is positive at every point. */
    public boolean isPositiveThroughout() {
        return firstShortfall().isEmpty();
    }

    public List<Position> positionsIn(Bucket bucket) {
        return List.copyOf(positions.get(bucket));
    }

    public CurrencyUnit currency() {
        return currency;
    }

    public LocalDate asOf() {
        return asOf;
    }

    /** The ladder as it is actually read: buckets, gaps and the running total. */
    public String render() {
        StringBuilder text = new StringBuilder();
        text.append("liquidity ladder ").append(currency.code())
                .append(" as of ").append(asOf).append('\n');
        text.append(String.format("%-18s %18s %18s%n", "bucket", "gap", "cumulative"));

        Money running = Money.zero(currency);
        for (Bucket bucket : Bucket.values()) {
            Money gap = gap(bucket);
            running = running.plus(gap);
            text.append(String.format("%-18s %18s %18s%n",
                    bucket.label(),
                    gap.toDecimal().toPlainString(),
                    running.toDecimal().toPlainString()));
        }
        return text.toString();
    }

    @Override
    public String toString() {
        return "LiquidityLadder[" + currency.code() + " as of " + asOf
                + (isPositiveThroughout() ? ", positive throughout"
                        : ", short " + worstShortfall() + " at " + firstShortfall().orElseThrow())
                + "]";
    }
}
