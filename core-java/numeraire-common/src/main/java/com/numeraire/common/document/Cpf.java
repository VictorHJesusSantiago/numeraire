package com.numeraire.common.document;

import java.util.Objects;

/**
 * A CPF: the Brazilian natural-person taxpayer number, eleven digits with two check digits.
 *
 * <p>The check digits are a weighted sum modulo eleven, and they are the reason this is a type
 * rather than a string. A CPF that fails them is not a CPF -- it is a typo, and catching it at the
 * edge is the difference between a rejected form and an account opened for a person who does not
 * exist. Under the Lei do Cadastro Positivo and the BACEN onboarding rules the number is also the
 * key everything else hangs off: the Pix key, the credit bureau query, the COAF report.
 *
 * <p>Stored as digits only. Formatting with dots and a dash is a display concern, and a system that
 * stores the punctuation ends up with the same person twice.
 */
public final class Cpf implements TaxIdentifier {

    private final String digits;

    private Cpf(String digits) {
        this.digits = digits;
    }

    /** @throws IllegalArgumentException if the check digits do not verify. */
    public static Cpf of(String value) {
        String digits = Documents.digitsOnly(Objects.requireNonNull(value, "value"));
        if (!isValid(digits)) {
            throw new IllegalArgumentException("not a valid CPF: " + value);
        }
        return new Cpf(digits);
    }

    public static boolean isValid(String value) {
        if (value == null) {
            return false;
        }
        String digits = Documents.digitsOnly(value);
        if (digits.length() != 11) {
            return false;
        }
        // All-equal numbers pass the arithmetic -- 111.111.111-11 checks out -- and are reserved as
        // invalid precisely because they would otherwise sail through every naive validator.
        if (Documents.allSameDigit(digits)) {
            return false;
        }
        return digits.charAt(9) == checkDigit(digits, 9)
                && digits.charAt(10) == checkDigit(digits, 10);
    }

    /**
     * The check digit at that position: weights running down from length+1, sum modulo eleven,
     * and a remainder below two means zero.
     */
    private static char checkDigit(String digits, int position) {
        int sum = 0;
        int weight = position + 1;
        for (int i = 0; i < position; i++) {
            sum += (digits.charAt(i) - '0') * weight--;
        }
        int remainder = sum % 11;
        return (char) ('0' + (remainder < 2 ? 0 : 11 - remainder));
    }

    @Override
    public String value() {
        return digits;
    }

    @Override
    public String country() {
        return "BR";
    }

    @Override
    public String kind() {
        return "CPF";
    }

    /** {@code 529.982.247-25}, the form a person recognises. */
    @Override
    public String formatted() {
        return digits.substring(0, 3) + "." + digits.substring(3, 6) + "."
                + digits.substring(6, 9) + "-" + digits.substring(9);
    }

    /** {@code ***.982.247-**}: what may appear in a statement, a log or a support screen. */
    @Override
    public String masked() {
        return "***." + digits.substring(3, 6) + "." + digits.substring(6, 9) + "-**";
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Cpf cpf && cpf.digits.equals(digits);
    }

    @Override
    public int hashCode() {
        return digits.hashCode();
    }

    @Override
    public String toString() {
        return formatted();
    }
}
