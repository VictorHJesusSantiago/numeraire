package com.numeraire.ach;

/**
 * The Standard Entry Class: what kind of authorisation stands behind an ACH entry.
 *
 * <p>Three characters on the batch header, and they decide the rules that apply -- how the
 * authorisation had to be obtained, how long the receiver has to return it, and what the
 * originator has to be able to produce if challenged.
 *
 * <p>The distinction that costs money is <b>consumer against corporate</b>. A consumer entry (PPD,
 * WEB, TEL) can be returned as unauthorised for sixty days; a corporate one (CCD, CTX) has two
 * banking days. Sending a consumer debit under CCD to get the shorter window is a scheme violation
 * with its own return code -- R05 -- and it is checked for.
 */
public enum SecCode {

    /** Prearranged payment and deposit: a consumer, on a written or similar authorisation. */
    PPD("Prearranged payment and deposit", true, "written or similar"),

    /** Corporate credit or debit: a company, on an agreement between the parties. */
    CCD("Corporate credit or debit", false, "an agreement between the parties"),

    /** Corporate trade exchange: a company, with remittance data in addenda records. */
    CTX("Corporate trade exchange", false, "an agreement between the parties"),

    /**
     * Internet-initiated: a consumer, authorised online.
     *
     * <p>Carries an additional obligation the others do not: the originator must use a commercially
     * reasonable fraud detection system, and must validate the routing number. It is the code most
     * fintech debits go out under.
     */
    WEB("Internet or mobile initiated", true, "an online authorisation"),

    /**
     * Telephone-initiated: a consumer, authorised by voice.
     *
     * <p>Requires either a recording of the authorisation or written confirmation sent before
     * settlement. An originator who has neither loses every dispute.
     */
    TEL("Telephone initiated", true, "a recorded or confirmed oral authorisation"),

    /** Represented cheque: a cheque that bounced, collected again electronically. */
    RCK("Represented cheque", true, "the cheque itself and a notice"),

    /** Accounts receivable: a consumer cheque converted at a lockbox. */
    ARC("Accounts receivable cheque conversion", true, "a notice before the cheque was sent");

    private final String description;
    private final boolean consumer;
    private final String authorisation;

    SecCode(String description, boolean consumer, String authorisation) {
        this.description = description;
        this.consumer = consumer;
        this.authorisation = authorisation;
    }

    public String description() {
        return description;
    }

    /** Whether this class is for consumer accounts, which carry the sixty-day return window. */
    public boolean isConsumer() {
        return consumer;
    }

    /** What the originator must be able to produce if the authorisation is challenged. */
    public String authorisationRequired() {
        return authorisation;
    }

    /** How long an unauthorised return may arrive: sixty days for a consumer, two for a company. */
    public ReturnCode.Window unauthorisedReturnWindow() {
        return consumer
                ? ReturnCode.Window.SIXTY_CALENDAR_DAYS
                : ReturnCode.Window.TWO_BANKING_DAYS;
    }

    /** Whether the originator must run fraud detection on entries of this class. */
    public boolean requiresFraudDetection() {
        return this == WEB;
    }
}
