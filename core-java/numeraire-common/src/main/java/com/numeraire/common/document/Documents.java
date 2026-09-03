package com.numeraire.common.document;

/** Small shared helpers for the document types. Not public API. */
final class Documents {

    private Documents() {
    }

    /** Strips everything that is not a digit, so a formatted and an unformatted value agree. */
    static String digitsOnly(String value) {
        StringBuilder digits = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character >= '0' && character <= '9') {
                digits.append(character);
            }
        }
        return digits.toString();
    }

    /**
     * Whether every digit is the same.
     *
     * <p>Repdigits satisfy the modulo-eleven arithmetic of both the CPF and the CNPJ, so they are
     * excluded by rule rather than by the checksum. They are also exactly what gets typed into a
     * form by someone testing whether validation exists.
     */
    static boolean allSameDigit(String digits) {
        if (digits.isEmpty()) {
            return false;
        }
        char first = digits.charAt(0);
        for (int i = 1; i < digits.length(); i++) {
            if (digits.charAt(i) != first) {
                return false;
            }
        }
        return true;
    }
}
