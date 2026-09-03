package com.numeraire.ledger;

/** A ledger operation that was refused: an unknown account, a closed one, a duplicate entry. */
public class LedgerException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LedgerException(String message) {
        super(message);
    }
}
