package com.numeraire.common.document;

import java.util.Objects;

/**
 * A nine-digit ABA routing transit number: the identifier for a US institution on ACH and Fedwire.
 *
 * <p>The checksum weights are 3, 7, 1 repeating, and the weighted sum must be a multiple of ten.
 * Unlike a modulo-eleven scheme it does not catch every transposition, but it catches every single
 * wrong digit, which is what a person typing from a cheque gets wrong.
 *
 * <p>The first two digits are a Federal Reserve district, and the ranges are meaningful: 00 is not
 * issued, 61 to 72 are thrift institutions, 80 is a traveller's cheque issuer. A number outside the
 * issued ranges is rejected here even though the checksum would accept it.
 */
public record AbaRoutingNumber(String value) {

    private static final int[] WEIGHTS = {3, 7, 1, 3, 7, 1, 3, 7, 1};

    public AbaRoutingNumber {
        Objects.requireNonNull(value, "value");
        if (!isValid(value)) {
            throw new IllegalArgumentException("not a valid ABA routing number: " + value);
        }
    }

    public static AbaRoutingNumber of(String raw) {
        return new AbaRoutingNumber(raw == null ? null : raw.replace("-", "").replace(" ", ""));
    }

    public static boolean isValid(String raw) {
        if (raw == null || raw.length() != 9) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            char character = raw.charAt(i);
            if (character < '0' || character > '9') {
                return false;
            }
            sum += (character - '0') * WEIGHTS[i];
        }
        if (sum % 10 != 0) {
            return false;
        }
        int prefix = Integer.parseInt(raw.substring(0, 2));
        boolean issued = (prefix >= 1 && prefix <= 12)     // Federal Reserve districts
                || (prefix >= 21 && prefix <= 32)          // thrift, primary
                || (prefix >= 61 && prefix <= 72)          // electronic transaction identifiers
                || prefix == 80;                           // traveller's cheques
        return issued;
    }

    /** The Federal Reserve district, one through twelve. */
    public int federalReserveDistrict() {
        int prefix = Integer.parseInt(value.substring(0, 2));
        return prefix > 12 ? prefix % 20 : prefix;
    }

    @Override
    public String toString() {
        return value;
    }
}
