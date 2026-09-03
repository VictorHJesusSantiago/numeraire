package com.numeraire.ledger;

import com.numeraire.common.money.CurrencyMismatchException;
import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A balanced set of postings, recorded as one indivisible fact.
 *
 * <p>The invariant is checked in the constructor and there is no way to build an entry that
 * violates it: within each currency, the debits equal the credits. That is what makes the ledger
 * self-checking -- if every entry balances then the trial balance is zero by construction, and any
 * non-zero trial balance means a bug in this class rather than a missing entry somewhere in a
 * million-row table. Validating on write rather than on read is the difference between finding the
 * defect and reconciling around it.
 *
 * <p>Currencies are balanced separately. A foreign-exchange entry legitimately has reais on one
 * side and dollars on the other, and requiring one global total to be zero would make it
 * impossible to record; requiring each currency to net to zero instead means the fx entry carries
 * its own gain or loss posting, which is exactly where that number belongs.
 *
 * <p>Two dates, deliberately. The value date is when the movement counts for interest and for the
 * accounting period; the recorded time is when the system learned of it. A payment received on
 * Friday and processed on Monday has Friday's value date and Monday's recording, and a system with
 * one date field has to choose which of the two to be wrong about.
 */
public final class JournalEntry {

    private final EntryId id;
    private final LocalDate valueDate;
    private final Instant recordedAt;
    private final String description;
    private final String reference;
    private final List<Posting> postings;
    private final EntryId reverses;

    private JournalEntry(
            EntryId id,
            LocalDate valueDate,
            Instant recordedAt,
            String description,
            String reference,
            List<Posting> postings,
            EntryId reverses) {
        this.id = id;
        this.valueDate = valueDate;
        this.recordedAt = recordedAt;
        this.description = description;
        this.reference = reference;
        this.postings = List.copyOf(postings);
        this.reverses = reverses;
    }

    // ------------------------------------------------------------------ construction

    public static Builder on(LocalDate valueDate) {
        return new Builder(valueDate);
    }

    /** Assembles an entry and checks that it balances. */
    public static final class Builder {

        private final LocalDate valueDate;
        private final List<Posting> postings = new ArrayList<>();
        private EntryId id;
        private Instant recordedAt = Instant.now();
        private String description = "";
        private String reference;
        private EntryId reverses;

        private Builder(LocalDate valueDate) {
            this.valueDate = Objects.requireNonNull(valueDate, "valueDate");
        }

        public Builder id(EntryId id) {
            this.id = id;
            return this;
        }

        public Builder recordedAt(Instant recordedAt) {
            this.recordedAt = Objects.requireNonNull(recordedAt, "recordedAt");
            return this;
        }

        public Builder describedAs(String description) {
            this.description = Objects.requireNonNull(description, "description");
            return this;
        }

        /** The external identifier this entry came from: a Pix end-to-end id, a card trace. */
        public Builder reference(String reference) {
            this.reference = reference;
            return this;
        }

        public Builder debit(AccountCode account, Money amount) {
            postings.add(Posting.debit(account, amount));
            return this;
        }

        public Builder credit(AccountCode account, Money amount) {
            postings.add(Posting.credit(account, amount));
            return this;
        }

        public Builder debit(AccountCode account, Money amount, String narrative) {
            postings.add(Posting.debit(account, amount, narrative));
            return this;
        }

        public Builder credit(AccountCode account, Money amount, String narrative) {
            postings.add(Posting.credit(account, amount, narrative));
            return this;
        }

        public Builder post(Posting posting) {
            postings.add(Objects.requireNonNull(posting, "posting"));
            return this;
        }

        Builder reversalOf(EntryId original) {
            this.reverses = original;
            return this;
        }

        public JournalEntry build() {
            return new JournalEntry(
                    id == null ? EntryId.next() : id,
                    valueDate,
                    recordedAt,
                    description,
                    reference,
                    validated(postings),
                    reverses);
        }
    }

    /**
     * Checks the invariant, and says exactly what is out by how much when it fails.
     *
     * <p>The message matters more than it looks. "Entry does not balance" sends someone to read a
     * hundred postings by hand; naming the currency and the difference usually identifies the line
     * immediately, because the difference is almost always one posting's amount or a rounding
     * remainder that was dropped instead of allocated.
     */
    private static List<Posting> validated(List<Posting> postings) {
        if (postings.isEmpty()) {
            throw new UnbalancedEntryException("an entry with no postings");
        }

        Map<CurrencyUnit, Long> netByCurrency = new LinkedHashMap<>();
        for (Posting posting : postings) {
            CurrencyUnit currency = posting.amount().currency();
            long signed = posting.isDebit()
                    ? posting.amount().minorUnits()
                    : -posting.amount().minorUnits();
            netByCurrency.merge(currency, signed, Math::addExact);
        }

        for (Map.Entry<CurrencyUnit, Long> net : netByCurrency.entrySet()) {
            if (net.getValue() != 0L) {
                Money difference = Money.ofMinor(net.getValue(), net.getKey());
                throw new UnbalancedEntryException(
                        "the entry does not balance in " + net.getKey().code()
                                + ": debits exceed credits by " + difference
                                + " (a negative figure means the credits exceed the debits)");
            }
        }
        return postings;
    }

    // ------------------------------------------------------------------ inspection

    public EntryId id() {
        return id;
    }

    /** When the movement counts, for interest and for the accounting period. */
    public LocalDate valueDate() {
        return valueDate;
    }

    /** When the system recorded it, which may be later. */
    public Instant recordedAt() {
        return recordedAt;
    }

    public String description() {
        return description;
    }

    public java.util.Optional<String> reference() {
        return java.util.Optional.ofNullable(reference);
    }

    public List<Posting> postings() {
        return postings;
    }

    /** The entry this one reverses, if it is a reversal. */
    public java.util.Optional<EntryId> reverses() {
        return java.util.Optional.ofNullable(reverses);
    }

    public boolean isReversal() {
        return reverses != null;
    }

    /** The currencies this entry touches; more than one for a foreign-exchange entry. */
    public List<CurrencyUnit> currencies() {
        List<CurrencyUnit> currencies = new ArrayList<>();
        for (Posting posting : postings) {
            if (!currencies.contains(posting.amount().currency())) {
                currencies.add(posting.amount().currency());
            }
        }
        return currencies;
    }

    /**
     * The total moved in one currency, counted on one side only.
     *
     * <p>Counting both sides doubles it, which is the classic mistake in a report of "volume
     * posted". The debits and the credits are the same money seen twice.
     */
    public Money total(CurrencyUnit currency) {
        long total = 0L;
        for (Posting posting : postings) {
            if (posting.isDebit() && posting.amount().currency().equals(currency)) {
                total = Math.addExact(total, posting.amount().minorUnits());
            }
        }
        return Money.ofMinor(total, currency);
    }

    /** The single-currency total, when the entry has exactly one currency. */
    public Money total() {
        List<CurrencyUnit> currencies = currencies();
        if (currencies.size() != 1) {
            throw new CurrencyMismatchException(currencies.get(0), currencies.get(1));
        }
        return total(currencies.get(0));
    }

    public List<Posting> postingsFor(AccountCode account) {
        List<Posting> matching = new ArrayList<>();
        for (Posting posting : postings) {
            if (posting.account().equals(account)) {
                matching.add(posting);
            }
        }
        return matching;
    }

    public boolean touches(AccountCode account) {
        return !postingsFor(account).isEmpty();
    }

    /**
     * The entry that undoes this one: every posting on the opposite side.
     *
     * <p>A reversal is a new entry, never an edit or a deletion. The original stays in the ledger
     * and both are visible on a statement, which is what an auditor and a customer both need --
     * money that appeared and then vanished with no trace is indistinguishable from fraud.
     */
    public JournalEntry reversal(LocalDate valueDate, String reason) {
        // The reference is derived rather than copied. Reusing the original's reference makes the
        // reversal collide with it under the ledger's own duplicate check, so the correction is
        // refused and the erroneous entry stands -- which is the worst of the available outcomes.
        // Deriving it keeps the reversal idempotent in its own right, so a redelivered instruction
        // to reverse does not reverse twice.
        Builder builder = on(valueDate)
                .describedAs(reason)
                .reference(reference == null ? null : "reversal:" + reference)
                .reversalOf(id);
        for (Posting posting : postings) {
            builder.post(posting.reversed());
        }
        return builder.build();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof JournalEntry entry && entry.id.equals(id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        text.append(valueDate).append(' ').append(id).append(' ').append(description);
        for (Posting posting : postings) {
            text.append("\n    ").append(posting);
        }
        return text.toString();
    }
}
