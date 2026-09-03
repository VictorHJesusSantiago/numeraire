package com.numeraire.cards.dispute;

/**
 * Why a cardholder's bank is taking the money back, and who is presumed to be at fault.
 *
 * <p>The reason code decides three things at once: the deadline, what evidence rebuts it, and --
 * before anything else -- whether the merchant ever had a chance. A fraud chargeback on a
 * transaction the merchant authenticated with 3-D Secure should not reach the merchant at all,
 * because liability shifted to the issuer; the same code on an unauthenticated transaction is the
 * merchant's loss almost regardless of what they can produce.
 *
 * <p>The four groups are the card networks' own, and the grouping is not cosmetic:
 *
 * <ul>
 *   <li><b>Fraud</b> -- the cardholder says it was not them. Rebutted by authentication, not by
 *       proof of delivery: proving the goods arrived proves nothing about who ordered them.
 *   <li><b>Authorisation</b> -- the merchant processed something the issuer did not approve.
 *       Almost never winnable, because the merchant chose to proceed.
 *   <li><b>Processing error</b> -- a duplicate, a wrong amount, a wrong currency. Usually the
 *       merchant's own mistake and usually cheapest to accept.
 *   <li><b>Consumer dispute</b> -- the goods never came, or were not as described. The only group
 *       where evidence routinely wins, and the only one where the merchant's records matter more
 *       than the payment data.
 * </ul>
 */
public enum ChargebackReason {

    // ------------------------------------------------------------------ fraud

    /** EMV liability shift: a counterfeit card used at a terminal that could not read the chip. */
    FRAUD_COUNTERFEIT("10.1", Group.FRAUD, 120,
            "Counterfeit card, EMV liability shift"),

    /** A card-present transaction the cardholder denies. */
    FRAUD_CARD_PRESENT("10.3", Group.FRAUD, 120,
            "Other fraud, card present environment"),

    /**
     * A card-not-present transaction the cardholder denies.
     *
     * <p>The commonest chargeback in online commerce, and the one 3-D Secure exists to move. With
     * authentication it goes to the issuer; without it, the merchant loses.
     */
    FRAUD_CARD_NOT_PRESENT("10.4", Group.FRAUD, 120,
            "Other fraud, card absent environment"),

    // ------------------------------------------------------------------ authorisation

    /** The authorisation was declined and the merchant processed the transaction anyway. */
    DECLINED_AUTHORISATION("11.1", Group.AUTHORISATION, 75,
            "Card recovery bulletin or declined authorisation"),

    /** No authorisation was sought at all. */
    NO_AUTHORISATION("11.3", Group.AUTHORISATION, 75,
            "No authorisation"),

    /** The authorisation expired before the transaction was cleared. */
    LATE_PRESENTMENT("12.1", Group.AUTHORISATION, 75,
            "Late presentment"),

    // ------------------------------------------------------------------ processing

    /** The same transaction was submitted twice. */
    DUPLICATE("12.6", Group.PROCESSING_ERROR, 75,
            "Duplicate processing"),

    /** The amount charged is not the amount agreed. */
    INCORRECT_AMOUNT("12.5", Group.PROCESSING_ERROR, 75,
            "Incorrect amount"),

    /** The transaction was cleared in the wrong currency. */
    INCORRECT_CURRENCY("12.4", Group.PROCESSING_ERROR, 75,
            "Incorrect currency"),

    /** A credit the merchant promised was never processed. */
    CREDIT_NOT_PROCESSED("13.6", Group.CONSUMER_DISPUTE, 120,
            "Credit not processed"),

    // ------------------------------------------------------------------ consumer disputes

    /** The goods or services never arrived. */
    NOT_RECEIVED("13.1", Group.CONSUMER_DISPUTE, 120,
            "Merchandise or services not received"),

    /** A recurring charge after the cardholder cancelled. */
    CANCELLED_RECURRING("13.2", Group.CONSUMER_DISPUTE, 120,
            "Cancelled recurring transaction"),

    /** The goods arrived and were not what was described. */
    NOT_AS_DESCRIBED("13.3", Group.CONSUMER_DISPUTE, 120,
            "Not as described or defective merchandise"),

    /** The goods were counterfeit. */
    COUNTERFEIT_MERCHANDISE("13.4", Group.CONSUMER_DISPUTE, 120,
            "Counterfeit merchandise");

    /** The four families of reason, and what each one is really about. */
    public enum Group {
        FRAUD, AUTHORISATION, PROCESSING_ERROR, CONSUMER_DISPUTE
    }

    private final String code;
    private final Group group;
    private final int deadlineDays;
    private final String description;

    ChargebackReason(String code, Group group, int deadlineDays, String description) {
        this.code = code;
        this.group = group;
        this.deadlineDays = deadlineDays;
        this.description = description;
    }

    public String code() {
        return code;
    }

    public Group group() {
        return group;
    }

    /**
     * How long the issuer has to raise it, from the transaction or the expected delivery date.
     *
     * <p>For goods that have not arrived the clock runs from when they were due, not from when they
     * were bought -- so a merchant selling something with a ninety-day lead time is exposed for a
     * hundred and twenty days after that, not after the sale.
     */
    public int deadlineDays() {
        return deadlineDays;
    }

    public String description() {
        return description;
    }

    /**
     * Whether authentication moves this chargeback to the issuer.
     *
     * <p>Only fraud. A merchant who authenticated a transaction and then failed to deliver the
     * goods is still liable for the non-delivery -- 3-D Secure moves fraud liability and nothing
     * else, and merchants who believe otherwise are surprised by their first 13.1.
     */
    public boolean shiftsWithAuthentication() {
        return group == Group.FRAUD;
    }

    /** Whether proof of delivery is the evidence that answers it. */
    public boolean answeredByDeliveryEvidence() {
        return this == NOT_RECEIVED;
    }

    /**
     * Whether the merchant has a realistic defence at all.
     *
     * <p>An authorisation chargeback almost never does: the merchant chose to proceed against a
     * decline, and no evidence changes that.
     */
    public boolean isDefensible() {
        return group != Group.AUTHORISATION;
    }
}
