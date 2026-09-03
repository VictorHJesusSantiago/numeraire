package com.numeraire.accounts;

/**
 * Where an account stands, and what it is allowed to do there.
 *
 * <p>Two flags rather than one, because blocking is not symmetric. An account frozen by a court
 * order stops paying out and keeps receiving; an account closed to new business keeps paying out
 * until it empties. Modelling status as a single "active" boolean forces every one of these into
 * either fully open or fully shut, and the operational answer is then to leave accounts open that
 * should not be.
 */
public enum AccountStatus {

    /** Open and unrestricted. */
    ACTIVE(true, true),

    /**
     * Frozen: no debits, credits still accepted.
     *
     * <p>A judicial block, a fraud investigation, a sanctions hit. Credits must keep working --
     * refusing an incoming salary because the account is under investigation is a harm to the
     * customer that the block was not intended to cause, and the money can be held rather than
     * bounced.
     */
    DEBIT_BLOCKED(false, true),

    /** Fully frozen: nothing moves in either direction. A court order that says so explicitly. */
    FROZEN(false, false),

    /**
     * Dormant: no customer movement for a long period.
     *
     * <p>Payments out are stopped until the customer is re-identified, because a dormant account is
     * a favourite vehicle for a takeover -- nobody is watching it, and the first thing the customer
     * knows is the money being gone.
     */
    DORMANT(false, true),

    /** Being closed: debits allowed so the balance can be paid out, no new credits. */
    CLOSING(true, false),

    /** Closed. The account stays in the ledger with its history and takes no further movement. */
    CLOSED(false, false);

    private final boolean debitsAllowed;
    private final boolean creditsAllowed;

    AccountStatus(boolean debitsAllowed, boolean creditsAllowed) {
        this.debitsAllowed = debitsAllowed;
        this.creditsAllowed = creditsAllowed;
    }

    public boolean debitsAllowed() {
        return debitsAllowed;
    }

    public boolean creditsAllowed() {
        return creditsAllowed;
    }

    public boolean isOpen() {
        return this != CLOSED;
    }

    /** Whether the customer can transact normally. */
    public boolean isFullyOperational() {
        return debitsAllowed && creditsAllowed;
    }
}
