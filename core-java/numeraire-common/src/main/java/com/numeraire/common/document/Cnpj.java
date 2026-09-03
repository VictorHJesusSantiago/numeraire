package com.numeraire.common.document;

import java.util.Objects;

/**
 * A CNPJ: the Brazilian legal-entity number, fourteen digits with two check digits.
 *
 * <p>Same modulo-eleven idea as the CPF, but the weights cycle from nine down to two rather than
 * running down monotonically, so the two algorithms are not interchangeable however similar they
 * look.
 *
 * <p>Digits nine through twelve are the branch: 0001 is the head office. Two CNPJs differing only
 * there are the same company at different addresses, which matters for a corporate onboarding, for
 * a group exposure limit, and for consolidating a relationship across branches.
 */
public final class Cnpj implements TaxIdentifier {

    private static final int[] WEIGHTS = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

    private final String digits;

    private Cnpj(String digits) {
        this.digits = digits;
    }

    public static Cnpj of(String value) {
        String digits = Documents.digitsOnly(Objects.requireNonNull(value, "value"));
        if (!isValid(digits)) {
            throw new IllegalArgumentException("not a valid CNPJ: " + value);
        }
        return new Cnpj(digits);
    }

    public static boolean isValid(String value) {
        if (value == null) {
            return false;
        }
        String digits = Documents.digitsOnly(value);
        if (digits.length() != 14 || Documents.allSameDigit(digits)) {
            return false;
        }
        return digits.charAt(12) == checkDigit(digits, 12)
                && digits.charAt(13) == checkDigit(digits, 13);
    }

    private static char checkDigit(String digits, int position) {
        int sum = 0;
        int offset = WEIGHTS.length - position;
        for (int i = 0; i < position; i++) {
            sum += (digits.charAt(i) - '0') * WEIGHTS[i + offset];
        }
        int remainder = sum % 11;
        return (char) ('0' + (remainder < 2 ? 0 : 11 - remainder));
    }

    /** The head-office root, the first eight digits: what a group-level limit is keyed on. */
    public String root() {
        return digits.substring(0, 8);
    }

    /** The four branch digits; 0001 is the head office. */
    public String branch() {
        return digits.substring(8, 12);
    }

    public boolean isHeadOffice() {
        return branch().equals("0001");
    }

    /** Whether this is another establishment of the same legal entity. */
    public boolean sameCompanyAs(Cnpj other) {
        return root().equals(other.root());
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
        return "CNPJ";
    }

    /** {@code 11.222.333/0001-81}. */
    @Override
    public String formatted() {
        return digits.substring(0, 2) + "." + digits.substring(2, 5) + "." + digits.substring(5, 8)
                + "/" + digits.substring(8, 12) + "-" + digits.substring(12);
    }

    @Override
    public String masked() {
        return "**.***." + digits.substring(5, 8) + "/" + digits.substring(8, 12) + "-**";
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Cnpj cnpj && cnpj.digits.equals(digits);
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
