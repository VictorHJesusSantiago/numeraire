package com.numeraire.cards.dispute;

/**
 * How a card-not-present transaction was authenticated, and where the fraud liability lands.
 *
 * <p>3-D Secure is not a fraud control that the industry adopted because it works well. It is a
 * <b>liability allocation mechanism</b>: a merchant who authenticates hands the fraud risk to the
 * issuer, and the issuer -- who now carries it -- gets to decide whether to challenge the
 * cardholder. That is the entire commercial point, and it is why merchants weigh the conversion
 * they lose at the authentication step against the chargebacks they stop paying for.
 *
 * <p>The outcome codes matter individually, and the one that catches people is
 * {@link #ATTEMPTED}. When the issuer is not participating or its system is down, the directory
 * server returns an attempt: the cardholder was not authenticated at all, and <b>the liability
 * shifts anyway</b>. A merchant who treats an attempt as a failure and declines the sale has
 * refused a transaction it could not have lost money on.
 *
 * <p>Under PSD2 in Europe the calculus changes again: strong customer authentication is mandatory
 * rather than optional, so the question is not whether to authenticate but whether an exemption
 * applies -- and claiming an exemption takes the liability back.
 */
public enum Authentication {

    /**
     * Fully authenticated. The cardholder proved who they were.
     *
     * <p>Fraud liability is the issuer's.
     */
    AUTHENTICATED(true, "Y", "the cardholder was authenticated"),

    /**
     * An attempt was made and could not complete: the issuer does not participate, or was down.
     *
     * <p>Fraud liability is the issuer's anyway. This is the case merchants decline unnecessarily.
     */
    ATTEMPTED(true, "A", "authentication was attempted and the issuer did not participate"),

    /**
     * The issuer declined to authenticate: it does not believe this is the cardholder.
     *
     * <p>No shift, and the transaction should not proceed. A merchant that proceeds after an N is
     * choosing to carry a risk the issuer has explicitly refused.
     */
    FAILED(false, "N", "the issuer refused to authenticate the cardholder"),

    /**
     * Authentication could not be performed -- a technical failure somewhere in the chain.
     *
     * <p>No shift.
     */
    UNAVAILABLE(false, "U", "authentication could not be performed"),

    /**
     * The merchant did not attempt authentication.
     *
     * <p>No shift. On a card-not-present fraud chargeback the merchant loses, and the evidence they
     * can produce is largely irrelevant.
     */
    NOT_ATTEMPTED(false, "-", "no authentication was attempted"),

    /**
     * An exemption was claimed: low value, a trusted beneficiary, low risk.
     *
     * <p>No shift. The merchant or its acquirer claimed the exemption and therefore keeps the
     * liability -- which is the trade: fewer authentication steps, more chargebacks.
     */
    EXEMPTED(false, "E", "an exemption from authentication was claimed");

    private final boolean shiftsLiability;
    private final String code;
    private final String description;

    Authentication(boolean shiftsLiability, String code, String description) {
        this.shiftsLiability = shiftsLiability;
        this.code = code;
        this.description = description;
    }

    /** The transaction status code the directory server returns. */
    public String code() {
        return code;
    }

    public String description() {
        return description;
    }

    /** Whether fraud liability moves to the issuer. */
    public boolean shiftsLiability() {
        return shiftsLiability;
    }

    /** Whether the transaction should be allowed to proceed at all. */
    public boolean shouldProceed() {
        return this != FAILED;
    }

    public static Authentication ofCode(String code) {
        for (Authentication value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("not a 3-D Secure status: " + code);
    }
}
