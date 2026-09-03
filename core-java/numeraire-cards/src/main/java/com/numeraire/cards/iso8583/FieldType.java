package com.numeraire.cards.iso8583;

/**
 * What kind of content a field holds, which decides how it is padded.
 *
 * <p>Padding direction is not a detail. A numeric field pads with zeros on the left, because an
 * amount is a number and 000000001000 is ten reais; an alphanumeric field pads with spaces on the
 * right, because a terminal identifier is a label and "TERM01  " is the same terminal as "TERM01".
 * Swapping the two turns an amount into a hundred million and a terminal id into one the acquirer
 * has never seen.
 */
public enum FieldType {

    /** Digits. Zero-padded on the left. */
    NUMERIC,

    /** Letters and digits. Space-padded on the right. */
    ALPHANUMERIC,

    /** Letters, digits and punctuation. Space-padded on the right. */
    ALPHANUMERIC_SPECIAL,

    /** Binary, carried as hex characters. Zero-padded on the left. */
    BINARY,

    /** Track data: digits plus the separators a magnetic stripe uses. */
    TRACK;

    public boolean padsLeft() {
        return this == NUMERIC || this == BINARY;
    }

    public char padCharacter() {
        return padsLeft() ? '0' : ' ';
    }
}
