package com.numeraire.ledger;

import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Every account's balance at a date, with the check that the whole book is consistent.
 *
 * <p>The oldest test in accounting and still the one that matters: total debits equal total credits.
 * Here it cannot fail, because every entry is required to balance before it is accepted -- which
 * makes running it a test of this codebase rather than of the data. That is the point. A trial
 * balance that comes out non-zero in a system built this way is a defect in the ledger, and it
 * should be found by a test rather than by an accountant in February.
 *
 * <p>Each currency is totalled separately, for the same reason journal entries balance per
 * currency: the sum of reais and dollars is not a number.
 */
public record TrialBalance(LocalDate asOf, List<Balance> balances) {

    public TrialBalance {
        Objects.requireNonNull(asOf, "asOf");
        balances = List.copyOf(balances);
    }

    /** The total debits in one currency. */
    public Money totalDebits(CurrencyUnit currency) {
        long total = 0L;
        for (Balance balance : balances) {
            if (balance.account().currency().equals(currency)) {
                total = Math.addExact(total, balance.debits().minorUnits());
            }
        }
        return Money.ofMinor(total, currency);
    }

    public Money totalCredits(CurrencyUnit currency) {
        long total = 0L;
        for (Balance balance : balances) {
            if (balance.account().currency().equals(currency)) {
                total = Math.addExact(total, balance.credits().minorUnits());
            }
        }
        return Money.ofMinor(total, currency);
    }

    /** Debits minus credits: zero in a consistent book. */
    public Money difference(CurrencyUnit currency) {
        return totalDebits(currency).minus(totalCredits(currency));
    }

    public boolean balances(CurrencyUnit currency) {
        return difference(currency).isZero();
    }

    /**
     * Whether the book balances in every currency it holds.
     *
     * <p>Named {@code isBalanced} rather than {@code balances} because the latter is already the
     * record's accessor for the list of balances.
     */
    public boolean isBalanced() {
        for (CurrencyUnit currency : currencies()) {
            if (!balances(currency)) {
                return false;
            }
        }
        return true;
    }

    /** @throws LedgerException naming the currency and the amount, if it does not balance. */
    public void requireBalanced() {
        for (CurrencyUnit currency : currencies()) {
            Money difference = difference(currency);
            if (!difference.isZero()) {
                throw new LedgerException("the trial balance is out by " + difference
                        + " at " + asOf + "; this is a defect in the ledger rather than in the data,"
                        + " since every entry is checked before it is accepted");
            }
        }
    }

    public List<CurrencyUnit> currencies() {
        List<CurrencyUnit> currencies = new ArrayList<>();
        for (Balance balance : balances) {
            CurrencyUnit currency = balance.account().currency();
            if (!currencies.contains(currency)) {
                currencies.add(currency);
            }
        }
        return currencies;
    }

    /** The accounts with a balance or any movement; the untouched ones are dropped. */
    public List<Balance> nonEmpty() {
        List<Balance> matching = new ArrayList<>();
        for (Balance balance : balances) {
            if (balance.hasMovement()) {
                matching.add(balance);
            }
        }
        return matching;
    }

    /**
     * The totals by account type, which is the shape of a balance sheet.
     *
     * <p>Assets should equal liabilities plus equity plus the period's retained result. That
     * identity is not asserted here because income and expense have not yet been closed into
     * equity -- doing that is a period-end operation, not a property of a trial balance.
     */
    public Map<AccountType, Money> byType(CurrencyUnit currency) {
        Map<AccountType, Money> totals = new LinkedHashMap<>();
        for (AccountType type : AccountType.values()) {
            totals.put(type, Money.zero(currency));
        }
        for (Balance balance : balances) {
            if (balance.account().currency().equals(currency)) {
                totals.merge(balance.account().type(), balance.signed(), Money::plus);
            }
        }
        return totals;
    }

    /** A fixed-width rendering, the way a trial balance is actually read. */
    public String render(CurrencyUnit currency) {
        StringBuilder text = new StringBuilder();
        text.append("trial balance ").append(currency.code())
                .append(asOf.equals(LocalDate.MAX) ? "" : " as of " + asOf).append('\n');
        text.append(String.format("%-32s %18s %18s%n", "account", "debit", "credit"));

        for (Balance balance : balances) {
            if (!balance.account().currency().equals(currency) || !balance.hasMovement()) {
                continue;
            }
            text.append(String.format("%-32s %18s %18s%n",
                    balance.account().code(),
                    balance.debits().isZero() ? "" : balance.debits().toDecimal().toPlainString(),
                    balance.credits().isZero() ? "" : balance.credits().toDecimal().toPlainString()));
        }

        text.append(String.format("%-32s %18s %18s%n", "",
                totalDebits(currency).toDecimal().toPlainString(),
                totalCredits(currency).toDecimal().toPlainString()));
        return text.toString();
    }

    @Override
    public String toString() {
        return "TrialBalance[" + balances.size() + " accounts, "
                + (isBalanced() ? "balanced" : "OUT OF BALANCE") + "]";
    }
}
