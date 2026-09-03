package com.numeraire.iso20022;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The ISO 20022 external reason codes: why a payment was rejected or returned.
 *
 * <p>These are the part of a status report that carries meaning. A payment rejected `AC04` is on a
 * closed account and will never succeed; one rejected `AM04` had insufficient funds and might
 * succeed tomorrow. A system that treats every rejection alike does both wrong things at once --
 * it retries the impossible and abandons the merely unlucky.
 *
 * <p>The codes are grouped here by what a processing system can do about them, which is the
 * question it actually has to answer. The grouping is a judgement and it is stated rather than
 * buried: {@code AC03}, an invalid creditor account number, is permanent because the same
 * instruction cannot fix itself, even though a corrected instruction would work.
 *
 * <p>An unrecognised code is never treated as success. The external code list is extended by the
 * registration authority and by scheme-specific additions, and defaulting an unfamiliar code to
 * "accepted" reports money as delivered that was not.
 */
public enum ReasonCode {

    // ------------------------------------------------------------------ permanent

    /** Incorrect account number. */
    AC01("Incorrect account number", Disposition.PERMANENT),
    /** Closed account number. */
    AC04("Closed account number", Disposition.PERMANENT),
    /** Blocked account. */
    AC06("Blocked account", Disposition.PERMANENT),
    /** Invalid creditor account type. */
    AC13("Invalid debtor account type", Disposition.PERMANENT),
    /** The creditor's agent is not registered under this identifier. */
    AGNT("Incorrect agent", Disposition.PERMANENT),
    /** The transaction currency is not one the account can hold. */
    AM03("Invalid currency", Disposition.PERMANENT),
    /** The amount exceeds what the scheme permits. */
    AM02("Amount exceeds the agreed limit", Disposition.PERMANENT),
    /** The debtor's name does not match the account. */
    BE01("Inconsistent with the end customer", Disposition.PERMANENT),
    /** The creditor is unknown at the receiving institution. */
    BE04("Missing or incorrect creditor address", Disposition.PERMANENT),
    /** Duplicate: this payment was already settled. */
    DUPL("Duplicate payment", Disposition.PERMANENT),
    /** The debtor did not authorise it. */
    MS03("Reason not specified by the agent", Disposition.PERMANENT),
    /** Regulatory reason -- a sanctions hit, typically. */
    RR04("Regulatory reason", Disposition.PERMANENT),

    // ------------------------------------------------------------------ transient

    /** Insufficient funds. */
    AM04("Insufficient funds", Disposition.TRANSIENT),
    /** The settlement date is not a business day, or has passed. */
    DT01("Invalid date", Disposition.TRANSIENT),
    /** The receiving institution's system was unavailable. */
    ED05("Settlement failed", Disposition.TRANSIENT),
    /** The transaction is pending and has not been decided. */
    NARR("Narrative -- see the accompanying text", Disposition.TRANSIENT),

    // ------------------------------------------------------------------ accepted

    /** Accepted, settlement completed. */
    ACSC("Accepted, settlement completed", Disposition.ACCEPTED),
    /** Accepted, technically validated. */
    ACTC("Accepted, technical validation successful", Disposition.ACCEPTED),
    /** Accepted, customer profile checks passed. */
    ACCP("Accepted, customer profile checks successful", Disposition.ACCEPTED);

    /** What a processing system can do about a code. */
    public enum Disposition {
        /** The payment went through. */
        ACCEPTED,
        /** The same instruction might succeed later. */
        TRANSIENT,
        /** The same instruction cannot succeed; a person has to change something. */
        PERMANENT,
        /** Not in this table. Never treated as success. */
        UNKNOWN
    }

    private static final Map<String, ReasonCode> BY_CODE = new LinkedHashMap<>();

    static {
        for (ReasonCode reason : values()) {
            BY_CODE.put(reason.name(), reason);
        }
    }

    private final String description;
    private final Disposition disposition;

    ReasonCode(String description, Disposition disposition) {
        this.description = description;
        this.disposition = disposition;
    }

    public String code() {
        return name();
    }

    public String description() {
        return description;
    }

    public Disposition disposition() {
        return disposition;
    }

    public boolean isWorthRetrying() {
        return disposition == Disposition.TRANSIENT;
    }

    public boolean needsIntervention() {
        return disposition == Disposition.PERMANENT;
    }

    /** Looks a code up, or reports it as unknown. Never returns an accepted code for one. */
    public static Disposition dispositionOf(String code) {
        ReasonCode reason = BY_CODE.get(code == null ? "" : code.trim().toUpperCase());
        return reason == null ? Disposition.UNKNOWN : reason.disposition;
    }

    public static java.util.Optional<ReasonCode> find(String code) {
        return java.util.Optional.ofNullable(
                BY_CODE.get(code == null ? "" : code.trim().toUpperCase()));
    }
}
