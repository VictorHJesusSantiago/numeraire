package com.numeraire.ledger;

/**
 * Thrown when a journal entry's debits do not equal its credits.
 *
 * <p>Unchecked, and never caught anywhere in this codebase. An unbalanced entry is not a condition
 * to handle -- it means the code that assembled the postings has a defect, and the correct
 * behaviour is to refuse the entry and fail loudly. Catching it and posting the difference to a
 * suspense account is a real pattern in real banks, and it is how a suspense account comes to hold
 * a balance nobody can explain.
 */
public class UnbalancedEntryException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UnbalancedEntryException(String message) {
        super(message);
    }
}
