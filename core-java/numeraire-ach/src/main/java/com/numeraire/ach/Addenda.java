package com.numeraire.ach;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * ACH addenda records: the remittance data that says what a payment is for.
 *
 * <p>An entry detail record carries the money and almost nothing about why. Eighty characters of
 * "individual name" is not an invoice reference, and a supplier receiving a payment for the exact
 * total of four invoices has no way to know which four. The addenda record is the answer, and its
 * absence is why so much corporate cash application is still done by hand.
 *
 * <p>How many are allowed depends on the Standard Entry Class, and the difference is large:
 *
 * <ul>
 *   <li><b>PPD, WEB, TEL</b> — one addenda record, 80 characters. Enough for a reference, not for a
 *       remittance advice.
 *   <li><b>CCD</b> — one addenda record. Corporate, and still only 80 characters.
 *   <li><b>CTX</b> — up to <b>9,999</b> addenda records, carrying a full EDI 820 remittance advice.
 *       This is the class a company uses when it pays a supplier for many invoices at once, and it
 *       is why CTX exists at all.
 * </ul>
 *
 * <p>Sending a multi-invoice payment as CCD because the file was easier to build is the commonest
 * reason a supplier cannot apply cash automatically. The format supports it; the sender chose not
 * to use it.
 */
public record Addenda(int typeCode, String paymentRelatedInformation, int sequenceNumber,
        int entrySequenceNumber) {

    /** The record is 94 characters like every other, and the payload is 80 of them. */
    public static final int PAYLOAD_LENGTH = 80;

    /** The ordinary remittance addenda. */
    public static final int TYPE_REMITTANCE = 5;

    /** The addenda that carries a return reason. */
    public static final int TYPE_RETURN = 99;

    public Addenda {
        Objects.requireNonNull(paymentRelatedInformation, "paymentRelatedInformation");
        if (paymentRelatedInformation.length() > PAYLOAD_LENGTH) {
            throw new IllegalArgumentException("an addenda payload is " + PAYLOAD_LENGTH
                    + " characters and this is " + paymentRelatedInformation.length()
                    + "; split it across records rather than truncating the reference");
        }
        if (sequenceNumber < 1) {
            throw new IllegalArgumentException("addenda are numbered from one");
        }
    }

    public static Addenda remittance(String information, int sequence, int entrySequence) {
        return new Addenda(TYPE_REMITTANCE, information, sequence, entrySequence);
    }

    /**
     * How many addenda a class permits.
     *
     * <p>The number is the whole reason CTX exists: it is the only class that can carry a
     * remittance advice for more than one invoice.
     */
    public static int maximumFor(SecCode secCode) {
        return switch (secCode) {
            case CTX -> 9_999;
            case PPD, WEB, TEL, CCD, RCK, ARC -> 1;
        };
    }

    /** Whether a class can carry a remittance advice for several invoices. */
    public static boolean supportsMultipleInvoices(SecCode secCode) {
        return maximumFor(secCode) > 1;
    }

    /**
     * Splits a remittance advice into records.
     *
     * <p>Split rather than truncated. A reference cut off at eighty characters identifies nothing,
     * and the supplier is back to applying cash by hand -- which is the problem the addenda solves.
     *
     * @throws IllegalArgumentException if the class cannot carry the number of records needed
     */
    public static List<Addenda> split(String advice, SecCode secCode, int entrySequence) {
        List<Addenda> records = new ArrayList<>();
        int position = 0;
        int sequence = 1;

        while (position < advice.length()) {
            int end = Math.min(position + PAYLOAD_LENGTH, advice.length());
            records.add(remittance(advice.substring(position, end), sequence, entrySequence));
            position = end;
            sequence++;
        }
        if (records.isEmpty()) {
            records.add(remittance("", 1, entrySequence));
        }

        int allowed = maximumFor(secCode);
        if (records.size() > allowed) {
            throw new IllegalArgumentException(secCode + " carries " + allowed
                    + " addenda record" + (allowed == 1 ? "" : "s") + " and this advice needs "
                    + records.size() + "; a multi-invoice payment is sent as CTX");
        }
        return records;
    }

    /**
     * Renders the 94-character record.
     *
     * <p>One for the record type, two for the addenda type, eighty for the payload, four for the
     * addenda sequence and seven for the entry it belongs to. That is exactly 94 with no filler --
     * the layout leaves no spare space, and adding any produces a record every operator rejects.
     */
    public String render() {
        return "7"
                + String.format("%02d", typeCode)
                + pad(paymentRelatedInformation, PAYLOAD_LENGTH)
                + String.format("%04d", sequenceNumber)
                + String.format("%07d", entrySequenceNumber);
    }

    private static String pad(String value, int length) {
        return value + " ".repeat(length - value.length());
    }

    /** Reassembles an advice from its records. */
    public static String reassemble(List<Addenda> records) {
        StringBuilder advice = new StringBuilder();
        records.stream()
                .sorted(java.util.Comparator.comparingInt(Addenda::sequenceNumber))
                .forEach(record -> advice.append(record.paymentRelatedInformation()));
        return advice.toString();
    }

    @Override
    public String toString() {
        return "Addenda[" + typeCode + " #" + sequenceNumber + " "
                + paymentRelatedInformation.strip() + "]";
    }
}
