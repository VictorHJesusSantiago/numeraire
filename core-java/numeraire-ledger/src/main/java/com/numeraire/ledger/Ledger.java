package com.numeraire.ledger;

import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * An append-only book of journal entries, with balances derived from them.
 *
 * <p>Append-only is the central design decision and everything else follows from it. There is no
 * method to amend an entry and none to delete one; a mistake is corrected by posting its reversal,
 * so the error and the correction both remain visible. A ledger that permits editing cannot answer
 * the question an auditor actually asks, which is not "what is the balance" but "what happened, and
 * in what order, and who did it".
 *
 * <p>Balances are computed from the entries rather than stored alongside them. A stored balance is
 * a second source of truth that drifts from the first -- one write succeeds and the other does not,
 * or a reversal updates the entry list and forgets the running total -- and reconciling the two is
 * a permanent tax. Recomputing is slower, and the honest trade is stated here rather than hidden:
 * this implementation walks the entries, which is fine for a book of this size and would need a
 * snapshot per accounting period at a real bank's volume.
 *
 * <p>Nothing here is persistent and nothing here is concurrent. The store is a map in memory, which
 * is deliberate for a system with no infrastructure behind it: the ledger's correctness is in its
 * invariants, and those are the same whether the entries live in a map or in a database.
 */
public final class Ledger {

    private final ChartOfAccounts chart;
    private final Map<EntryId, JournalEntry> entries = new LinkedHashMap<>();
    private final Map<String, EntryId> byReference = new HashMap<>();
    private final Map<EntryId, EntryId> reversedBy = new HashMap<>();

    public Ledger(ChartOfAccounts chart) {
        this.chart = Objects.requireNonNull(chart, "chart");
    }

    public ChartOfAccounts chart() {
        return chart;
    }

    // ------------------------------------------------------------------ posting

    /**
     * Records an entry, after checking it against the chart of accounts.
     *
     * <p>The entry already balances -- {@link JournalEntry} guarantees that -- so what is checked
     * here is everything that depends on the book rather than on the entry alone: that each account
     * exists, that it accepts postings, and that the posting is in the account's own currency.
     *
     * <p>The last of those is the one that catches real bugs. An entry balancing in dollars can
     * still be wrong if one of its postings lands on a real-denominated account, and the result is
     * a balance that is arithmetically consistent and economically meaningless.
     */
    public JournalEntry post(JournalEntry entry) {
        Objects.requireNonNull(entry, "entry");

        if (entries.containsKey(entry.id())) {
            throw new LedgerException("the entry " + entry.id() + " is already posted");
        }

        for (Posting posting : entry.postings()) {
            LedgerAccount account = chart.require(posting.account());
            if (!account.open()) {
                throw new LedgerException("the account " + account.code()
                        + " is closed and cannot take a posting");
            }
            if (!account.postingAllowed()) {
                throw new LedgerException("the account " + account.code()
                        + " is a heading; post to one of its children instead");
            }
            if (!account.currency().equals(posting.amount().currency())) {
                throw new LedgerException("the account " + account.code() + " is in "
                        + account.currency().code() + " and the posting is "
                        + posting.amount() + "; the entry balances but the posting is misdirected");
            }
        }

        entry.reference().ifPresent(reference -> {
            EntryId existing = byReference.get(reference);
            if (existing != null) {
                throw new DuplicateEntryException(reference, existing);
            }
        });

        entries.put(entry.id(), entry);
        entry.reference().ifPresent(reference -> byReference.put(reference, entry.id()));
        entry.reverses().ifPresent(original -> reversedBy.put(original, entry.id()));
        return entry;
    }

    /**
     * Records the entry, or returns the one already posted under the same reference.
     *
     * <p>This is what makes a payment rail safe to retry. A Pix message redelivered after a
     * timeout, a card authorisation retried by the acquirer, a file reprocessed after a partial
     * failure -- all of them arrive with the same external identifier, and all of them must move
     * money exactly once. The alternative is a duplicate credit that has to be clawed back from a
     * customer who has already spent it.
     */
    public JournalEntry postOnce(JournalEntry entry) {
        Optional<String> reference = entry.reference();
        if (reference.isPresent()) {
            EntryId existing = byReference.get(reference.get());
            if (existing != null) {
                return entries.get(existing);
            }
        }
        return post(entry);
    }

    /**
     * Posts the reversal of an existing entry.
     *
     * <p>An entry can only be reversed once. Reversing twice restores the original movement, which
     * is a real incident: a support agent and a batch job both reverse the same failed payment, and
     * the customer is debited a second time.
     */
    public JournalEntry reverse(EntryId original, LocalDate valueDate, String reason) {
        JournalEntry entry = entries.get(original);
        if (entry == null) {
            throw new LedgerException("no such entry: " + original);
        }
        if (reversedBy.containsKey(original)) {
            throw new LedgerException("the entry " + original + " was already reversed by "
                    + reversedBy.get(original));
        }
        return post(entry.reversal(valueDate, reason));
    }

    // ------------------------------------------------------------------ reading

    public Optional<JournalEntry> find(EntryId id) {
        return Optional.ofNullable(entries.get(id));
    }

    public Optional<JournalEntry> findByReference(String reference) {
        EntryId id = byReference.get(reference);
        return id == null ? Optional.empty() : Optional.of(entries.get(id));
    }

    public boolean isReversed(EntryId id) {
        return reversedBy.containsKey(id);
    }

    public Optional<EntryId> reversalOf(EntryId id) {
        return Optional.ofNullable(reversedBy.get(id));
    }

    /** Every entry, in the order they were posted. */
    public List<JournalEntry> entries() {
        return List.copyOf(entries.values());
    }

    public int size() {
        return entries.size();
    }

    /** The entries whose value date falls in the half-open range. */
    public List<JournalEntry> between(LocalDate from, LocalDate toExclusive) {
        List<JournalEntry> matching = new ArrayList<>();
        for (JournalEntry entry : entries.values()) {
            LocalDate date = entry.valueDate();
            if (!date.isBefore(from) && date.isBefore(toExclusive)) {
                matching.add(entry);
            }
        }
        return matching;
    }

    /** The entries touching one account, in posting order. */
    public List<JournalEntry> entriesFor(AccountCode account) {
        List<JournalEntry> matching = new ArrayList<>();
        for (JournalEntry entry : entries.values()) {
            if (entry.touches(account)) {
                matching.add(entry);
            }
        }
        return matching;
    }

    // ------------------------------------------------------------------ balances

    /** The balance of one account, over every entry ever posted. */
    public Balance balanceOf(AccountCode code) {
        return balanceAsOf(code, LocalDate.MAX);
    }

    /**
     * The balance as it stood at the end of the given date, by value date.
     *
     * <p>By value date rather than by recording time, because that is what a balance means to a
     * customer and to an accountant: money received on Friday is in Friday's balance even if the
     * system learned of it on Monday. A statement built on recording time shows a different figure
     * from the one the interest was calculated on.
     */
    public Balance balanceAsOf(AccountCode code, LocalDate date) {
        LedgerAccount account = chart.require(code);
        long debits = 0L;
        long credits = 0L;

        for (JournalEntry entry : entries.values()) {
            if (entry.valueDate().isAfter(date)) {
                continue;
            }
            for (Posting posting : entry.postings()) {
                if (!posting.account().equals(code)) {
                    continue;
                }
                if (posting.isDebit()) {
                    debits = Math.addExact(debits, posting.amount().minorUnits());
                } else {
                    credits = Math.addExact(credits, posting.amount().minorUnits());
                }
            }
        }

        return new Balance(
                account,
                Money.ofMinor(debits, account.currency()),
                Money.ofMinor(credits, account.currency()));
    }

    /**
     * The balance of a heading: its own postings plus everything beneath it.
     *
     * <p>The reason a heading exists. "Total customer deposits" is one number made of thousands of
     * accounts, and it has to be derived rather than maintained, or it will disagree with its own
     * detail.
     */
    public Balance rolledUpBalance(AccountCode ancestor, LocalDate date) {
        LedgerAccount heading = chart.require(ancestor);
        long debits = 0L;
        long credits = 0L;

        for (LedgerAccount account : chart.under(ancestor)) {
            Balance balance = balanceAsOf(account.code(), date);
            debits = Math.addExact(debits, balance.debits().minorUnits());
            credits = Math.addExact(credits, balance.credits().minorUnits());
        }

        return new Balance(
                heading,
                Money.ofMinor(debits, heading.currency()),
                Money.ofMinor(credits, heading.currency()));
    }

    /**
     * Every account's balance, and the proof that the book is internally consistent.
     *
     * <p>The total debits must equal the total credits in every currency. It is guaranteed by the
     * fact that each entry balances, which makes this a check on the ledger's own implementation
     * rather than on the data -- and that is exactly what makes it worth running: if it is ever
     * non-zero, the defect is in this class.
     */
    public TrialBalance trialBalance(LocalDate date) {
        List<Balance> balances = new ArrayList<>();
        for (LedgerAccount account : chart.all()) {
            if (account.postingAllowed()) {
                balances.add(balanceAsOf(account.code(), date));
            }
        }
        return new TrialBalance(date, balances);
    }

    public TrialBalance trialBalance() {
        return trialBalance(LocalDate.MAX);
    }

    /**
     * The running statement of an account: every movement with the balance after it.
     *
     * <p>Ordered by value date and then by entry identifier, which is what makes the running
     * balance sensible. Ordering by entry identifier alone puts a back-dated correction at the end
     * where its running balance is meaningless; ordering by value date alone leaves same-day
     * entries in an arbitrary order, and the ULID's monotonicity settles those in creation order.
     */
    public List<StatementLine> statement(AccountCode code, LocalDate from, LocalDate toExclusive) {
        LedgerAccount account = chart.require(code);
        List<JournalEntry> relevant = new ArrayList<>();
        for (JournalEntry entry : entries.values()) {
            LocalDate date = entry.valueDate();
            if (entry.touches(code) && !date.isBefore(from) && date.isBefore(toExclusive)) {
                relevant.add(entry);
            }
        }
        relevant.sort((left, right) -> {
            int byDate = left.valueDate().compareTo(right.valueDate());
            return byDate != 0 ? byDate : left.id().compareTo(right.id());
        });

        Money running = balanceAsOf(code, from.minusDays(1)).signed();
        List<StatementLine> lines = new ArrayList<>();
        for (JournalEntry entry : relevant) {
            for (Posting posting : entry.postingsFor(code)) {
                running = running.plus(posting.signedEffectOn(account.type()));
                lines.add(new StatementLine(entry, posting, running));
            }
        }
        return lines;
    }

    /** The opening balance for a statement period: everything up to the day before it starts. */
    public Balance openingBalance(AccountCode code, LocalDate from) {
        return balanceAsOf(code, from.minusDays(1));
    }

    /** The currencies any account in the chart is denominated in. */
    public List<CurrencyUnit> currencies() {
        List<CurrencyUnit> currencies = new ArrayList<>();
        for (LedgerAccount account : chart.all()) {
            if (!currencies.contains(account.currency())) {
                currencies.add(account.currency());
            }
        }
        return currencies;
    }

    @Override
    public String toString() {
        return "Ledger[" + entries.size() + " entries over " + chart.size() + " accounts]";
    }
}
