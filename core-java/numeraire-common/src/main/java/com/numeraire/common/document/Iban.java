package com.numeraire.common.document;

import java.math.BigInteger;
import java.util.Map;
import java.util.Objects;

/**
 * An IBAN, validated by the ISO 13616 mod-97 check.
 *
 * <p>The check is the point. An IBAN is typed by a person into a screen to move money to a stranger
 * in another country, where a single wrong character means the funds arrive at someone else's
 * account and recall is a manual, days-long, frequently unsuccessful process. The mod-97 rule
 * catches every single-character error and every transposition of adjacent characters, which is
 * most of what people actually get wrong.
 *
 * <p>The length is country-specific and is checked too, because mod-97 alone accepts a string of
 * the wrong length one time in ninety-seven.
 */
public final class Iban {

    /** ISO 13616 registry lengths for the countries this platform sends to. */
    private static final Map<String, Integer> LENGTHS = Map.ofEntries(
            Map.entry("AD", 24), Map.entry("AE", 23), Map.entry("AT", 20), Map.entry("BE", 16),
            Map.entry("BG", 22), Map.entry("BH", 22), Map.entry("BR", 29), Map.entry("CH", 21),
            Map.entry("CY", 28), Map.entry("CZ", 24), Map.entry("DE", 22), Map.entry("DK", 18),
            Map.entry("EE", 20), Map.entry("ES", 24), Map.entry("FI", 18), Map.entry("FR", 27),
            Map.entry("GB", 22), Map.entry("GI", 23), Map.entry("GR", 27), Map.entry("HR", 21),
            Map.entry("HU", 28), Map.entry("IE", 22), Map.entry("IL", 23), Map.entry("IS", 26),
            Map.entry("IT", 27), Map.entry("KW", 30), Map.entry("LI", 21), Map.entry("LT", 20),
            Map.entry("LU", 20), Map.entry("LV", 21), Map.entry("MC", 27), Map.entry("MT", 31),
            Map.entry("NL", 18), Map.entry("NO", 15), Map.entry("PL", 28), Map.entry("PT", 25),
            Map.entry("RO", 24), Map.entry("SA", 24), Map.entry("SE", 24), Map.entry("SI", 19),
            Map.entry("SK", 24), Map.entry("SM", 27), Map.entry("TR", 26));

    private final String value;

    private Iban(String value) {
        this.value = value;
    }

    public static Iban of(String raw) {
        String normalised = normalise(Objects.requireNonNull(raw, "raw"));
        if (!isValid(normalised)) {
            throw new IllegalArgumentException("not a valid IBAN: " + raw);
        }
        return new Iban(normalised);
    }

    public static boolean isValid(String raw) {
        if (raw == null) {
            return false;
        }
        String value = normalise(raw);
        if (value.length() < 5 || value.length() > 34) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            boolean alphanumeric = (character >= '0' && character <= '9')
                    || (character >= 'A' && character <= 'Z');
            if (!alphanumeric) {
                return false;
            }
        }
        String country = value.substring(0, 2);
        if (country.charAt(0) < 'A' || country.charAt(1) < 'A') {
            return false;
        }
        Integer expected = LENGTHS.get(country);
        if (expected != null && value.length() != expected) {
            return false;
        }
        return mod97(value) == 1;
    }

    /**
     * The ISO 7064 mod-97-10 check: rotate the first four characters to the end, turn letters into
     * two-digit numbers from A=10, and the whole thing modulo 97 must be 1.
     */
    private static int mod97(String value) {
        String rotated = value.substring(4) + value.substring(0, 4);
        StringBuilder numeric = new StringBuilder(rotated.length() * 2);
        for (int i = 0; i < rotated.length(); i++) {
            char character = rotated.charAt(i);
            if (character >= 'A' && character <= 'Z') {
                numeric.append(character - 'A' + 10);
            } else {
                numeric.append(character);
            }
        }
        return new BigInteger(numeric.toString()).mod(BigInteger.valueOf(97)).intValue();
    }

    /** Computes the two check digits for a country and account part, as an issuer does. */
    public static Iban assemble(String country, String bban) {
        String candidate = country.toUpperCase() + "00" + normalise(bban);
        int remainder = mod97(candidate);
        int check = 98 - remainder;
        return of(country.toUpperCase() + (check < 10 ? "0" + check : String.valueOf(check)) + normalise(bban));
    }

    private static String normalise(String raw) {
        return raw.replace(" ", "").replace("-", "").toUpperCase();
    }

    public String value() {
        return value;
    }

    public String country() {
        return value.substring(0, 2);
    }

    public String checkDigits() {
        return value.substring(2, 4);
    }

    /** The basic bank account number: everything the country defines for itself. */
    public String bban() {
        return value.substring(4);
    }

    /** Grouped in fours, the way it is printed on an invoice. */
    public String formatted() {
        StringBuilder formatted = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            if (i > 0 && i % 4 == 0) {
                formatted.append(' ');
            }
            formatted.append(value.charAt(i));
        }
        return formatted.toString();
    }

    public String masked() {
        return value.substring(0, 4) + " **** **** " + value.substring(value.length() - 4);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Iban iban && iban.value.equals(value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    @Override
    public String toString() {
        return formatted();
    }
}
