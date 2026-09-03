package com.numeraire.ledger;

import com.numeraire.common.money.CurrencyUnit;
import java.util.Objects;

/**
 * An account in the chart of accounts: a code, a type, and the one currency it is denominated in.
 *
 * <p>One currency per account, always. A single account holding several currencies has no
 * meaningful balance -- adding dollars to reais is the error {@code CurrencyMismatchException}
 * exists to prevent, and an account that permits it moves that error from the edge to the report.
 * A bank that takes deposits in three currencies has three deposit accounts, and the balance sheet
 * translates them at a stated rate on a stated date rather than pretending they were ever one
 * number.
 *
 * <p>Accounts can be closed but never deleted. A deleted account takes its history with it, and the
 * periods it appeared in stop reconciling.
 */
public record LedgerAccount(
        AccountCode code,
        String name,
        AccountType type,
        CurrencyUnit currency,
        boolean postingAllowed,
        boolean open) {

    public LedgerAccount {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(currency, "currency");
    }

    /** An account that postings can be made to. */
    public static LedgerAccount postable(
            AccountCode code, String name, AccountType type, CurrencyUnit currency) {
        return new LedgerAccount(code, name, type, currency, true, true);
    }

    /**
     * A heading that exists only to be rolled up into: postings to it are refused.
     *
     * <p>Real charts of accounts distinguish these. Posting directly to a control account rather
     * than to one of its children is how a balance ends up in a total that no detail explains, and
     * refusing it at the ledger is far cheaper than finding it at a month end.
     */
    public static LedgerAccount heading(
            AccountCode code, String name, AccountType type, CurrencyUnit currency) {
        return new LedgerAccount(code, name, type, currency, false, true);
    }

    public LedgerAccount closed() {
        return new LedgerAccount(code, name, type, currency, postingAllowed, false);
    }

    public LedgerAccount reopened() {
        return new LedgerAccount(code, name, type, currency, postingAllowed, true);
    }

    /** Whether a posting may be made to this account right now. */
    public boolean acceptsPostings() {
        return open && postingAllowed;
    }

    public Side increasesOn() {
        return type.increasesOn();
    }

    @Override
    public String toString() {
        return code + " " + name + " (" + type + ", " + currency.code() + ")";
    }
}
