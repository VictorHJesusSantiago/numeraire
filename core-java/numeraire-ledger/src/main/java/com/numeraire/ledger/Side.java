package com.numeraire.ledger;

/**
 * Debit or credit.
 *
 * <p>The words carry no meaning of their own -- a debit is not an increase and not a decrease. It
 * is one of two columns, and which one increases an account depends on what kind of account it is.
 * A customer's deposit is a liability of the bank, so paying money in credits it; the bank's cash
 * is an asset, so the same payment debits that. The two entries together are what makes the books
 * balance, and it is why a customer's balance being "negative" in the ledger is normal rather than
 * alarming: it is on the other side.
 *
 * <p>Storing an amount as a signed number and dropping the side is the mistake this type exists to
 * prevent. Sign alone cannot distinguish a credit to an asset from a debit to a liability, and a
 * trial balance built from signed numbers cannot be checked.
 */
public enum Side {

    DEBIT("D"),
    CREDIT("C");

    private final String code;

    Side(String code) {
        this.code = code;
    }

    /** The single letter used in statement files, CNAB records and reports. */
    public String code() {
        return code;
    }

    public Side opposite() {
        return this == DEBIT ? CREDIT : DEBIT;
    }

    public boolean isDebit() {
        return this == DEBIT;
    }

    public boolean isCredit() {
        return this == CREDIT;
    }

    public static Side ofCode(String code) {
        return switch (code == null ? "" : code.toUpperCase()) {
            case "D", "DEBIT", "DR" -> DEBIT;
            case "C", "CREDIT", "CR" -> CREDIT;
            default -> throw new IllegalArgumentException("not a side: " + code);
        };
    }
}
