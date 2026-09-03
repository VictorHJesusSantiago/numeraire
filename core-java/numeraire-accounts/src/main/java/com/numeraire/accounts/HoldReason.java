package com.numeraire.accounts;

/** Why funds are held: it decides precedence, expiry and who may release them. */
public enum HoldReason {

    /** A card authorisation waiting for the acquirer to present it. */
    CARD_AUTHORISATION(true),

    /** A scheduled payment whose funds are reserved until its execution date. */
    SCHEDULED_PAYMENT(true),

    /** A cheque or a deposit not yet cleared. */
    UNCLEARED_FUNDS(true),

    /** A judicial order over a specific amount -- a penhora or a bloqueio judicial. */
    JUDICIAL(false),

    /** A fraud investigation holding a suspicious credit before the customer can move it. */
    FRAUD_INVESTIGATION(false),

    /** A guarantee: funds pledged against a loan or a card limit. */
    COLLATERAL(false);

    private final boolean expires;

    HoldReason(boolean expires) {
        this.expires = expires;
    }

    /**
     * Whether the hold releases itself when its time runs out.
     *
     * <p>Operational holds expire; legal ones do not. A card authorisation that never expires leaves
     * a customer's money unusable for a purchase the merchant abandoned weeks ago, and it is one of
     * the most common real complaints against card issuers. A judicial hold that expires by itself
     * is a court order the bank stopped obeying.
     */
    public boolean expires() {
        return expires;
    }

    /** Whether the customer's own service channel may lift it. */
    public boolean customerReleasable() {
        return this == SCHEDULED_PAYMENT;
    }
}
