package com.numeraire.treasury;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reconciling a nostro account: what our books say against what the correspondent's statement says.
 *
 * <p>The two words are one relationship seen from two sides. <b>Nostro</b> is "our account with
 * you" -- the bank's own money, held abroad, in the correspondent's books as a liability.
 * <b>Vostro</b> is "your account with us", the mirror image. A bank holding dollars in New York has
 * a nostro there; the New York bank has a vostro for it. Getting them the wrong way round inverts
 * every sign in the reconciliation, which is why the terms survive despite being confusing.
 *
 * <p><b>The two sides are never equal, and that is normal.</b> Items in transit -- a payment we
 * have booked and the correspondent has not yet -- account for most of the difference on any given
 * day. A reconciliation is not the search for a zero; it is the search for a difference that is
 * fully explained by items whose age is reasonable.
 *
 * <p>The signal is age, not size. A large item outstanding for one day is a payment in flight. A
 * small one outstanding for ninety days is money that has gone somewhere unexplained, and it is
 * exactly what a fraud looks like: small enough not to be noticed, old enough that nobody
 * remembers.
 */
public final class NostroReconciliation {

    /** Beyond this, an outstanding item stops being in transit and starts being a problem. */
    public static final int AGEING_THRESHOLD_DAYS = 5;

    /** Beyond this it is investigated as a possible loss. */
    public static final int STALE_THRESHOLD_DAYS = 30;

    private final String correspondent;
    private final Money ourBalance;
    private final Money theirBalance;
    private final LocalDate asOf;
    private final List<Item> ourItems = new ArrayList<>();
    private final List<Item> theirItems = new ArrayList<>();

    /** One movement on one side of the relationship. */
    public record Item(String reference, Money amount, LocalDate bookedOn, boolean debit) {

        public Item {
            Objects.requireNonNull(reference, "reference");
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(bookedOn, "bookedOn");
        }

        public Money signed() {
            return debit ? amount.negated() : amount;
        }

        public long ageAt(LocalDate on) {
            return ChronoUnit.DAYS.between(bookedOn, on);
        }
    }

    /** An item on one side with no match on the other. */
    public record Unmatched(Item item, Side side, long ageDays) {

        /** In transit, ageing, or stale. */
        public Severity severity() {
            if (ageDays <= AGEING_THRESHOLD_DAYS) {
                return Severity.IN_TRANSIT;
            }
            return ageDays <= STALE_THRESHOLD_DAYS ? Severity.AGEING : Severity.STALE;
        }
    }

    public enum Side {
        /** Booked by us, not by them. */
        OURS,
        /** Booked by them, not by us. */
        THEIRS
    }

    public enum Severity {
        /** Normal. A payment in flight. */
        IN_TRANSIT,
        /** Worth asking about. */
        AGEING,
        /**
         * Investigated as a possible loss.
         *
         * <p>A small item outstanding for ninety days is what a fraud looks like: small enough not
         * to be noticed, old enough that nobody remembers.
         */
        STALE
    }

    public NostroReconciliation(
            String correspondent, Money ourBalance, Money theirBalance, LocalDate asOf) {
        this.correspondent = Objects.requireNonNull(correspondent, "correspondent");
        this.ourBalance = Objects.requireNonNull(ourBalance, "ourBalance");
        this.theirBalance = Objects.requireNonNull(theirBalance, "theirBalance");
        this.asOf = Objects.requireNonNull(asOf, "asOf");
        if (!ourBalance.hasSameCurrencyAs(theirBalance)) {
            throw new IllegalArgumentException(
                    "the two sides of a nostro are the same currency: "
                            + ourBalance.currency().code() + " and " + theirBalance.currency().code());
        }
    }

    /** A movement in our own books. */
    public NostroReconciliation ours(Item item) {
        ourItems.add(item);
        return this;
    }

    /** A movement on the correspondent's statement. */
    public NostroReconciliation theirs(Item item) {
        theirItems.add(item);
        return this;
    }

    // ------------------------------------------------------------------ the difference

    /**
     * The raw difference between the two balances.
     *
     * <p>Rarely zero, and a reconciliation that expects zero is looking for the wrong thing.
     */
    public Money difference() {
        return ourBalance.minus(theirBalance);
    }

    /**
     * The items on each side that the other has not booked.
     *
     * <p>Matched by reference. Matching by amount and date instead is what produces false matches
     * between two payments of the same round figure on the same day, and they are common.
     */
    public List<Unmatched> unmatched() {
        Map<String, Item> theirsByReference = new LinkedHashMap<>();
        for (Item item : theirItems) {
            theirsByReference.put(item.reference(), item);
        }
        Map<String, Item> oursByReference = new LinkedHashMap<>();
        for (Item item : ourItems) {
            oursByReference.put(item.reference(), item);
        }

        List<Unmatched> unmatched = new ArrayList<>();
        for (Item item : ourItems) {
            if (!theirsByReference.containsKey(item.reference())) {
                unmatched.add(new Unmatched(item, Side.OURS, item.ageAt(asOf)));
            }
        }
        for (Item item : theirItems) {
            if (!oursByReference.containsKey(item.reference())) {
                unmatched.add(new Unmatched(item, Side.THEIRS, item.ageAt(asOf)));
            }
        }
        return unmatched;
    }

    /**
     * The difference that the unmatched items do not explain.
     *
     * <p>This is the number that matters. A difference fully explained by items in transit is a
     * reconciled account; anything left over is money that is genuinely missing on one side, and it
     * has to be found rather than carried forward.
     */
    public Money unexplained() {
        Money explained = Money.zero(ourBalance.currency());
        for (Unmatched entry : unmatched()) {
            // An item we booked and they did not raises our balance relative to theirs; one they
            // booked and we did not does the reverse.
            explained = entry.side() == Side.OURS
                    ? explained.plus(entry.item().signed())
                    : explained.minus(entry.item().signed());
        }
        return difference().minus(explained);
    }

    /** Whether everything is accounted for. */
    public boolean isReconciled() {
        return unexplained().isZero();
    }

    /** The unmatched items old enough to be a problem. */
    public List<Unmatched> ageing() {
        return unmatched().stream()
                .filter(entry -> entry.severity() != Severity.IN_TRANSIT)
                .toList();
    }

    /** The unmatched items old enough to be investigated as a loss. */
    public List<Unmatched> stale() {
        return unmatched().stream()
                .filter(entry -> entry.severity() == Severity.STALE)
                .toList();
    }

    /** The findings, in the words a reconciliation report uses. */
    public List<String> findings() {
        List<String> findings = new ArrayList<>();

        if (!isReconciled()) {
            findings.add("an unexplained difference of " + unexplained()
                    + " remains after every item in transit is accounted for");
        }
        for (Unmatched entry : stale()) {
            findings.add(entry.item().amount() + " under " + entry.item().reference()
                    + " has been outstanding on the " + entry.side() + " side for "
                    + entry.ageDays() + " days and should be investigated as a possible loss");
        }
        long ageingCount = ageing().size() - stale().size();
        if (ageingCount > 0) {
            findings.add(ageingCount + " item(s) are older than " + AGEING_THRESHOLD_DAYS
                    + " days and are no longer plausibly in transit");
        }
        return findings;
    }

    public String correspondent() {
        return correspondent;
    }

    public Money ourBalance() {
        return ourBalance;
    }

    public Money theirBalance() {
        return theirBalance;
    }

    @Override
    public String toString() {
        return "NostroReconciliation[" + correspondent + " " + ourBalance + " against "
                + theirBalance + (isReconciled() ? ", reconciled" : ", " + unexplained()
                        + " unexplained") + "]";
    }
}
