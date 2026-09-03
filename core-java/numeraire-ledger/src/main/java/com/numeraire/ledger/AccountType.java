package com.numeraire.ledger;

/**
 * The five kinds of account, and the side that increases each.
 *
 * <p>This is the whole of double-entry bookkeeping in one enum. Assets and expenses increase on the
 * debit side; liabilities, equity and income increase on the credit side. Everything else -- the
 * trial balance, the balance sheet, the sign a customer sees on a statement -- follows from it.
 *
 * <p>The classification also decides where an account lands in the financial statements, which is
 * why it is fixed when the account is opened and cannot be changed afterwards. Reclassifying a live
 * account moves historical balances between the balance sheet and the income statement, and the
 * prior period no longer reconciles.
 */
public enum AccountType {

    /** What the bank owns or is owed: cash, reserves at the central bank, loans to customers. */
    ASSET(Side.DEBIT, true),

    /** What the bank owes: customer deposits, borrowings, payables. */
    LIABILITY(Side.CREDIT, true),

    /** The residual: capital, retained earnings. */
    EQUITY(Side.CREDIT, true),

    /** Revenue: interest earned, fees, interchange. */
    INCOME(Side.CREDIT, false),

    /** Cost: interest paid, provisions, operating expense. */
    EXPENSE(Side.DEBIT, false);

    private final Side increasesOn;
    private final boolean balanceSheet;

    AccountType(Side increasesOn, boolean balanceSheet) {
        this.increasesOn = increasesOn;
        this.balanceSheet = balanceSheet;
    }

    /** The side a posting must be on to make this kind of account larger. */
    public Side increasesOn() {
        return increasesOn;
    }

    public Side decreasesOn() {
        return increasesOn.opposite();
    }

    /** Whether it appears on the balance sheet rather than the income statement. */
    public boolean isBalanceSheet() {
        return balanceSheet;
    }

    /**
     * Whether the balance carries forward across a financial year.
     *
     * <p>Income and expense accounts do not: they are closed into equity at year end and start the
     * next year at zero. A report that carries them forward shows a bank that has earned its entire
     * history's revenue in the current year.
     */
    public boolean carriesForward() {
        return balanceSheet;
    }
}
