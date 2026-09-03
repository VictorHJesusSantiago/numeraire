package com.numeraire.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class LedgerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private static final AccountCode CASH = AccountCode.of("1.1.cash");
    private static final AccountCode RESERVES = AccountCode.of("1.1.reserves");
    private static final AccountCode LOANS = AccountCode.of("1.2.loans");
    private static final AccountCode DEPOSITS = AccountCode.of("2.1.deposits");
    private static final AccountCode FEES = AccountCode.of("4.1.fees");
    private static final AccountCode ASSETS = AccountCode.of("1");

    private ChartOfAccounts chart;
    private Ledger ledger;

    @BeforeEach
    void setUp() {
        chart = new ChartOfAccounts()
                .heading("1", "Assets", AccountType.ASSET, Currencies.BRL)
                .heading("1.1", "Cash and equivalents", AccountType.ASSET, Currencies.BRL)
                .account("1.1.cash", "Vault cash", AccountType.ASSET, Currencies.BRL)
                .account("1.1.reserves", "Reserves at BACEN", AccountType.ASSET, Currencies.BRL)
                .heading("1.2", "Lending", AccountType.ASSET, Currencies.BRL)
                .account("1.2.loans", "Loans to customers", AccountType.ASSET, Currencies.BRL)
                .heading("2", "Liabilities", AccountType.LIABILITY, Currencies.BRL)
                .heading("2.1", "Customer funds", AccountType.LIABILITY, Currencies.BRL)
                .account("2.1.deposits", "Demand deposits", AccountType.LIABILITY, Currencies.BRL)
                .heading("4", "Income", AccountType.INCOME, Currencies.BRL)
                .heading("4.1", "Fees and commissions", AccountType.INCOME, Currencies.BRL)
                .account("4.1.fees", "Fee income", AccountType.INCOME, Currencies.BRL);
        ledger = new Ledger(chart);
    }

    private JournalEntry deposit(Money amount, String reference) {
        return JournalEntry.on(TODAY)
                .describedAs("cash deposit")
                .reference(reference)
                .debit(CASH, amount)
                .credit(DEPOSITS, amount)
                .build();
    }

    @Nested
    class TheBalancingInvariant {

        @Test
        @DisplayName("an entry whose debits and credits differ cannot be built at all")
        void refusesUnbalancedEntries() {
            UnbalancedEntryException refusal = assertThrows(UnbalancedEntryException.class, () ->
                    JournalEntry.on(TODAY)
                            .debit(CASH, Money.major(100, Currencies.BRL))
                            .credit(DEPOSITS, Money.major(90, Currencies.BRL))
                            .build());

            // The message names the currency and the difference, because "does not balance" sends
            // someone to read a hundred postings by hand.
            assertTrue(refusal.getMessage().contains("BRL"), refusal.getMessage());
            assertTrue(refusal.getMessage().contains("10.00"), refusal.getMessage());
        }

        @Test
        @DisplayName("an entry with no postings is refused")
        void refusesEmptyEntries() {
            assertThrows(UnbalancedEntryException.class, () -> JournalEntry.on(TODAY).build());
        }

        @Test
        @DisplayName("many postings balance as long as the two sides total the same")
        void allowsCompoundEntries() {
            Money hundred = Money.major(100, Currencies.BRL);
            JournalEntry entry = JournalEntry.on(TODAY)
                    .debit(CASH, Money.major(60, Currencies.BRL))
                    .debit(RESERVES, Money.major(40, Currencies.BRL))
                    .credit(DEPOSITS, hundred)
                    .build();

            assertEquals(3, entry.postings().size());
            assertEquals(hundred, entry.total(), "counted on one side only, not doubled");
        }

        @Test
        @DisplayName("each currency balances on its own, so an fx entry is possible")
        void balancesPerCurrency() {
            // Reais in, dollars out. Requiring one global total to be zero would make this
            // impossible to record; requiring each currency to net to zero is what lets the entry
            // carry its own two legs.
            JournalEntry entry = JournalEntry.on(TODAY)
                    .describedAs("fx: sell BRL, buy USD")
                    .debit(AccountCode.of("1.1.cash"), Money.major(550, Currencies.BRL))
                    .credit(AccountCode.of("2.1.deposits"), Money.major(550, Currencies.BRL))
                    .debit(AccountCode.of("1.1.reserves"), Money.major(100, Currencies.USD))
                    .credit(AccountCode.of("1.2.loans"), Money.major(100, Currencies.USD))
                    .build();

            assertEquals(2, entry.currencies().size());
            assertEquals(Money.major(550, Currencies.BRL), entry.total(Currencies.BRL));
            assertEquals(Money.major(100, Currencies.USD), entry.total(Currencies.USD));
        }

        @Test
        @DisplayName("one currency balancing does not excuse another that does not")
        void refusesWhenOneCurrencyIsOut() {
            UnbalancedEntryException refusal = assertThrows(UnbalancedEntryException.class, () ->
                    JournalEntry.on(TODAY)
                            .debit(CASH, Money.major(550, Currencies.BRL))
                            .credit(DEPOSITS, Money.major(550, Currencies.BRL))
                            .debit(RESERVES, Money.major(100, Currencies.USD))
                            .credit(LOANS, Money.major(99, Currencies.USD))
                            .build());
            assertTrue(refusal.getMessage().contains("USD"), refusal.getMessage());
        }

        @Test
        @DisplayName("a posting amount is positive and the side carries the direction")
        void refusesNegativePostings() {
            // Allowing a negative debit would mean the same movement can be written two ways, and
            // no check that an entry balances could be trusted.
            assertThrows(IllegalArgumentException.class,
                    () -> Posting.debit(CASH, Money.major(-5, Currencies.BRL)));
            assertThrows(IllegalArgumentException.class,
                    () -> Posting.credit(CASH, Money.zero(Currencies.BRL)));
        }
    }

    @Nested
    class PostingRules {

        @Test
        @DisplayName("an account that was never declared cannot be posted to")
        void refusesUnknownAccounts() {
            JournalEntry entry = JournalEntry.on(TODAY)
                    .debit(AccountCode.of("9.9.invented"), Money.major(10, Currencies.BRL))
                    .credit(DEPOSITS, Money.major(10, Currencies.BRL))
                    .build();

            LedgerException refusal = assertThrows(LedgerException.class, () -> ledger.post(entry));
            assertTrue(refusal.getMessage().contains("9.9.invented"));
        }

        @Test
        @DisplayName("a heading is not postable: post to one of its children")
        void refusesPostingToHeadings() {
            JournalEntry entry = JournalEntry.on(TODAY)
                    .debit(AccountCode.of("1.1"), Money.major(10, Currencies.BRL))
                    .credit(DEPOSITS, Money.major(10, Currencies.BRL))
                    .build();

            LedgerException refusal = assertThrows(LedgerException.class, () -> ledger.post(entry));
            assertTrue(refusal.getMessage().contains("heading"), refusal.getMessage());
        }

        @Test
        @DisplayName("a balanced entry can still be misdirected onto the wrong currency's account")
        void refusesCurrencyMismatchAgainstTheAccount() {
            // The entry balances in dollars. Both accounts are in reais. Arithmetically consistent
            // and economically meaningless -- which is why the check is against the chart, not the
            // entry.
            JournalEntry entry = JournalEntry.on(TODAY)
                    .debit(CASH, Money.major(10, Currencies.USD))
                    .credit(DEPOSITS, Money.major(10, Currencies.USD))
                    .build();

            LedgerException refusal = assertThrows(LedgerException.class, () -> ledger.post(entry));
            assertTrue(refusal.getMessage().contains("misdirected"), refusal.getMessage());
        }

        @Test
        @DisplayName("a closed account takes no further postings but keeps its history")
        void refusesClosedAccounts() {
            ledger.post(deposit(Money.major(100, Currencies.BRL), "ref-1"));
            chart.close(CASH);

            assertThrows(LedgerException.class,
                    () -> ledger.post(deposit(Money.major(50, Currencies.BRL), "ref-2")));
            assertEquals(Money.major(100, Currencies.BRL), ledger.balanceOf(CASH).signed(),
                    "the history is still there");
        }

        @Test
        @DisplayName("a child cannot be a different type or currency from its parent")
        void enforcesHierarchyConsistency() {
            assertThrows(LedgerException.class, () -> chart.account(
                    "1.1.wrong", "A liability under an asset", AccountType.LIABILITY, Currencies.BRL));
            assertThrows(LedgerException.class, () -> chart.account(
                    "1.1.dollars", "Dollars under a real heading", AccountType.ASSET, Currencies.USD));
            assertThrows(LedgerException.class, () -> chart.account(
                    "7.1.orphan", "No parent declared", AccountType.ASSET, Currencies.BRL));
        }
    }

    @Nested
    class Idempotency {

        @Test
        @DisplayName("the same reference cannot be posted twice")
        void refusesDuplicateReferences() {
            ledger.post(deposit(Money.major(100, Currencies.BRL), "E2E-abc123"));

            DuplicateEntryException refusal = assertThrows(DuplicateEntryException.class,
                    () -> ledger.post(deposit(Money.major(100, Currencies.BRL), "E2E-abc123")));
            assertEquals("E2E-abc123", refusal.reference());
        }

        @Test
        @DisplayName("a redelivered message returns the original entry instead of moving money again")
        void postOnceIsSafeToRetry() {
            // What makes a payment rail safe: the acquirer retries after a timeout, the message is
            // redelivered, and the customer must be credited exactly once.
            JournalEntry first = ledger.postOnce(deposit(Money.major(100, Currencies.BRL), "E2E-x"));
            JournalEntry again = ledger.postOnce(deposit(Money.major(100, Currencies.BRL), "E2E-x"));

            assertSame(first, again);
            assertEquals(1, ledger.size());
            assertEquals(Money.major(100, Currencies.BRL), ledger.balanceOf(DEPOSITS).signed());
        }
    }

    @Nested
    class Reversals {

        @Test
        @DisplayName("a reversal is a new entry, and both stay visible")
        void reversalIsAppendOnly() {
            JournalEntry original = ledger.post(deposit(Money.major(100, Currencies.BRL), "ref-1"));
            JournalEntry reversal = ledger.reverse(original.id(), TODAY, "keyed in error");

            assertEquals(2, ledger.size(), "nothing was deleted");
            assertTrue(reversal.isReversal());
            assertEquals(original.id(), reversal.reverses().orElseThrow());
            assertTrue(ledger.isReversed(original.id()));
            assertTrue(ledger.balanceOf(CASH).isZero(), "the money is back where it was");
            assertTrue(ledger.balanceOf(CASH).hasMovement(), "but the account was used");
        }

        @Test
        @DisplayName("an entry can only be reversed once")
        void refusesDoubleReversal() {
            // A support agent and a batch job both reverse the same failed payment. Reversing twice
            // restores the original movement and debits the customer a second time.
            JournalEntry original = ledger.post(deposit(Money.major(100, Currencies.BRL), "ref-1"));
            ledger.reverse(original.id(), TODAY, "first");

            LedgerException refusal = assertThrows(LedgerException.class,
                    () -> ledger.reverse(original.id(), TODAY, "second"));
            assertTrue(refusal.getMessage().contains("already reversed"));
        }

        @Test
        @DisplayName("the reversal of a reversal is refused too, by the same rule")
        void reversalsAreThemselvesReversibleOnlyOnce() {
            JournalEntry original = ledger.post(deposit(Money.major(100, Currencies.BRL), "ref-1"));
            JournalEntry reversal = ledger.reverse(original.id(), TODAY, "wrong");
            JournalEntry rereversal = ledger.reverse(reversal.id(), TODAY, "actually it was right");

            assertEquals(3, ledger.size());
            assertEquals(Money.major(100, Currencies.BRL), ledger.balanceOf(CASH).signed());

            // Each of the first two has now been reversed once, so neither can be reversed again.
            // The third has not, so it still can -- the rule is one reversal per entry, not a
            // limit on the length of the chain.
            assertThrows(LedgerException.class,
                    () -> ledger.reverse(original.id(), TODAY, "again"));
            assertThrows(LedgerException.class,
                    () -> ledger.reverse(reversal.id(), TODAY, "again"));
            assertFalse(ledger.isReversed(rereversal.id()));
        }
    }

    @Nested
    class Balances {

        @Test
        @DisplayName("a liability is positive for the customer, not negative")
        void signedBalanceUsesTheAccountsOwnSide() {
            ledger.post(deposit(Money.major(100, Currencies.BRL), "ref-1"));

            Balance deposits = ledger.balanceOf(DEPOSITS);
            assertEquals(Money.major(100, Currencies.BRL), deposits.signed(),
                    "a depositor with money reads as positive");
            assertEquals(Money.major(-100, Currencies.BRL), deposits.net(),
                    "debits minus credits is the raw form the trial balance uses");
            assertEquals(Side.CREDIT, deposits.side().orElseThrow());
            assertTrue(deposits.isOnItsNormalSide());
        }

        @Test
        @DisplayName("both totals are kept, so a used account differs from an untouched one")
        void keepsBothSides() {
            ledger.post(deposit(Money.major(100, Currencies.BRL), "in"));
            ledger.post(JournalEntry.on(TODAY).reference("out")
                    .debit(DEPOSITS, Money.major(100, Currencies.BRL))
                    .credit(CASH, Money.major(100, Currencies.BRL))
                    .build());

            Balance cash = ledger.balanceOf(CASH);
            assertTrue(cash.isZero());
            assertEquals(Money.major(200, Currencies.BRL), cash.turnover(),
                    "turnover is what dormancy and pass-through reporting look at");
        }

        @Test
        @DisplayName("a balance is as of a value date, not as of when the system heard about it")
        void balancesByValueDate() {
            ledger.post(JournalEntry.on(LocalDate.of(2026, 3, 5)).reference("friday")
                    .debit(CASH, Money.major(100, Currencies.BRL))
                    .credit(DEPOSITS, Money.major(100, Currencies.BRL))
                    .build());
            ledger.post(JournalEntry.on(LocalDate.of(2026, 3, 9)).reference("monday")
                    .debit(CASH, Money.major(50, Currencies.BRL))
                    .credit(DEPOSITS, Money.major(50, Currencies.BRL))
                    .build());

            assertEquals(Money.major(100, Currencies.BRL),
                    ledger.balanceAsOf(CASH, LocalDate.of(2026, 3, 5)).signed());
            assertTrue(ledger.balanceAsOf(CASH, LocalDate.of(2026, 3, 4)).isZero());
            assertEquals(Money.major(150, Currencies.BRL),
                    ledger.balanceAsOf(CASH, LocalDate.of(2026, 3, 9)).signed());
        }

        @Test
        @DisplayName("a heading totals its children")
        void rollsUpByPrefix() {
            ledger.post(deposit(Money.major(100, Currencies.BRL), "cash"));
            ledger.post(JournalEntry.on(TODAY).reference("reserves")
                    .debit(RESERVES, Money.major(40, Currencies.BRL))
                    .credit(DEPOSITS, Money.major(40, Currencies.BRL))
                    .build());
            ledger.post(JournalEntry.on(TODAY).reference("loan")
                    .debit(LOANS, Money.major(70, Currencies.BRL))
                    .credit(DEPOSITS, Money.major(70, Currencies.BRL))
                    .build());

            assertEquals(Money.major(140, Currencies.BRL),
                    ledger.rolledUpBalance(AccountCode.of("1.1"), LocalDate.MAX).signed());
            assertEquals(Money.major(210, Currencies.BRL),
                    ledger.rolledUpBalance(ASSETS, LocalDate.MAX).signed());
        }

        @Test
        @DisplayName("roll-up matches on whole segments, so 1.10 is not under 1.1")
        void rollUpDoesNotMatchPartialSegments() {
            // A plain startsWith would double-count a whole branch of the tree in every total.
            assertTrue(AccountCode.of("1.1.cash").isUnder(AccountCode.of("1.1")));
            assertFalse(AccountCode.of("1.10.other").isUnder(AccountCode.of("1.1")));
        }
    }

    @Nested
    class TheTrialBalance {

        @Test
        @DisplayName("it balances after any sequence of entries and reversals")
        void alwaysBalances() {
            // The property, not an example. Every entry is checked when it is built, so a non-zero
            // trial balance here would be a defect in the ledger itself.
            Random random = new Random(20260310L);
            List<AccountCode> postable = List.of(CASH, RESERVES, LOANS, DEPOSITS, FEES);
            List<EntryId> posted = new java.util.ArrayList<>();

            for (int i = 0; i < 2_000; i++) {
                if (!posted.isEmpty() && random.nextInt(10) == 0) {
                    EntryId victim = posted.remove(random.nextInt(posted.size()));
                    if (!ledger.isReversed(victim)) {
                        ledger.reverse(victim, TODAY, "randomised reversal");
                    }
                    continue;
                }

                AccountCode from = postable.get(random.nextInt(postable.size()));
                AccountCode to = postable.get(random.nextInt(postable.size()));
                if (from.equals(to)) {
                    continue;
                }
                Money amount = Money.ofMinor(1 + random.nextLong(1_000_000L), Currencies.BRL);
                posted.add(ledger.post(JournalEntry.on(TODAY.plusDays(random.nextInt(30)))
                        .reference("r-" + i)
                        .debit(from, amount)
                        .credit(to, amount)
                        .build()).id());
            }

            TrialBalance trial = ledger.trialBalance();
            assertTrue(trial.isBalanced(), trial.toString());
            trial.requireBalanced();
            assertTrue(trial.difference(Currencies.BRL).isZero());
        }

        @Test
        @DisplayName("an empty book balances")
        void emptyBookBalances() {
            assertTrue(ledger.trialBalance().isBalanced());
        }

        @Test
        @DisplayName("it renders as the columns an accountant reads")
        void renders() {
            ledger.post(deposit(Money.major(100, Currencies.BRL), "ref-1"));
            String rendered = ledger.trialBalance().render(Currencies.BRL);

            assertTrue(rendered.contains("1.1.cash"));
            assertTrue(rendered.contains("2.1.deposits"));
            assertTrue(rendered.contains("100.00"));
        }
    }

    @Nested
    class Statements {

        @Test
        @DisplayName("the running balance is carried on the line, and it adds up")
        void runsABalance() {
            ledger.post(JournalEntry.on(LocalDate.of(2026, 3, 1)).reference("a")
                    .describedAs("salary")
                    .debit(CASH, Money.major(1000, Currencies.BRL))
                    .credit(DEPOSITS, Money.major(1000, Currencies.BRL))
                    .build());
            ledger.post(JournalEntry.on(LocalDate.of(2026, 3, 5)).reference("b")
                    .describedAs("rent")
                    .debit(DEPOSITS, Money.major(300, Currencies.BRL))
                    .credit(CASH, Money.major(300, Currencies.BRL))
                    .build());

            List<StatementLine> lines = ledger.statement(
                    DEPOSITS, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 4, 1));

            assertEquals(2, lines.size());
            assertEquals(Money.major(1000, Currencies.BRL), lines.get(0).runningBalance());
            assertEquals(Money.major(700, Currencies.BRL), lines.get(1).runningBalance());
            assertEquals("salary", lines.get(0).description());
            assertEquals(Side.DEBIT, lines.get(1).side());
        }

        @Test
        @DisplayName("a statement opens from the balance carried in, not from zero")
        void carriesTheOpeningBalance() {
            ledger.post(JournalEntry.on(LocalDate.of(2026, 2, 20)).reference("before")
                    .debit(CASH, Money.major(500, Currencies.BRL))
                    .credit(DEPOSITS, Money.major(500, Currencies.BRL))
                    .build());
            ledger.post(JournalEntry.on(LocalDate.of(2026, 3, 2)).reference("during")
                    .debit(CASH, Money.major(100, Currencies.BRL))
                    .credit(DEPOSITS, Money.major(100, Currencies.BRL))
                    .build());

            LocalDate from = LocalDate.of(2026, 3, 1);
            assertEquals(Money.major(500, Currencies.BRL),
                    ledger.openingBalance(DEPOSITS, from).signed());

            List<StatementLine> lines = ledger.statement(DEPOSITS, from, LocalDate.of(2026, 4, 1));
            assertEquals(1, lines.size());
            assertEquals(Money.major(600, Currencies.BRL), lines.get(0).runningBalance(),
                    "the period's movement on top of what was carried in");
        }

        @Test
        @DisplayName("same-day entries keep their creation order")
        void sameDayEntriesAreOrdered() {
            // Ordering by value date alone leaves them arbitrary, and a statement can show the
            // withdrawal before the deposit that funded it. The identifier is monotonic, so it
            // settles the tie.
            for (int i = 1; i <= 20; i++) {
                ledger.post(JournalEntry.on(TODAY).reference("n-" + i)
                        .debit(CASH, Money.major(i, Currencies.BRL))
                        .credit(DEPOSITS, Money.major(i, Currencies.BRL))
                        .build());
            }

            List<StatementLine> lines = ledger.statement(CASH, TODAY, TODAY.plusDays(1));
            assertEquals(20, lines.size());
            for (int i = 0; i < 20; i++) {
                assertEquals(Money.major(i + 1, Currencies.BRL), lines.get(i).amount(),
                        "line " + i + " is out of order");
            }
        }
    }
}
