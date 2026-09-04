package com.numeraire.sepa;

/**
 * Where a collection sits in the life of its mandate.
 *
 * <p>The sequence type is on the wire for every direct debit, and it is not decoration: the
 * debtor's bank uses it to decide whether the collection is expected. A recurring collection
 * arriving as {@code FRST} against a mandate already used is rejected, and a first collection
 * arriving as {@code RCUR} against a mandate the bank has never seen is rejected too.
 *
 * <p>The rule that catches people is that <b>the first collection of a mandate is FRST and every
 * later one is RCUR</b>, so a creditor has to remember which mandates it has already used. A system
 * that sends FRST every time works until the debtor's bank starts checking, and then every
 * collection fails at once.
 *
 * <p>Since the 2016 rulebook the distinction is no longer mandatory for the timing -- FRST and RCUR
 * both settle at the same lead time -- but banks still validate the sequence against the mandate,
 * so it still has to be right.
 */
public enum SequenceType {

    /** The first collection under a mandate. */
    FRST("first collection"),

    /** Any collection after the first. */
    RCUR("recurrent collection"),

    /**
     * A single collection under a mandate that will never be used again.
     *
     * <p>The mandate is consumed by it. A second collection against a one-off mandate is not a
     * sequencing error to correct -- there is no mandate left to correct it against.
     */
    OOFF("one-off collection"),

    /**
     * The last collection under the mandate, which is cancelled by it.
     *
     * <p>Rarely used in practice, because a creditor that sends FNAL and then needs one more
     * collection has to have a new mandate signed.
     */
    FNAL("final collection");

    private final String description;

    SequenceType(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }

    /** Whether the mandate can be used again after a collection of this type. */
    public boolean leavesMandateUsable() {
        return this == FRST || this == RCUR;
    }

    /** Whether this type may only be the first use of a mandate. */
    public boolean requiresUnusedMandate() {
        return this == FRST || this == OOFF;
    }

    /** What a mandate's next collection should be, given what it has already had. */
    public static SequenceType next(boolean everCollected) {
        return everCollected ? RCUR : FRST;
    }
}
