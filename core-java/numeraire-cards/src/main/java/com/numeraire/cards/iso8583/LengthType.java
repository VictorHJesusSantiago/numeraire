package com.numeraire.cards.iso8583;

/**
 * Whether a field has a fixed length or carries its own.
 *
 * <p>The variable forms prefix the content with its length in decimal digits -- two for LLVAR, three
 * for LLLVAR. Those prefix digits are not part of the field's declared maximum: an LLVAR field
 * declared as 19 occupies 21 characters on the wire, and code that forgets the prefix reads every
 * subsequent field two characters out of place. That failure is spectacular and immediate, which is
 * the one merciful thing about it.
 */
public enum LengthType {

    FIXED(0),
    LLVAR(2),
    LLLVAR(3);

    private final int prefixDigits;

    LengthType(int prefixDigits) {
        this.prefixDigits = prefixDigits;
    }

    /** How many digits precede the content. Zero for a fixed field. */
    public int prefixDigits() {
        return prefixDigits;
    }

    public boolean isVariable() {
        return prefixDigits > 0;
    }
}
