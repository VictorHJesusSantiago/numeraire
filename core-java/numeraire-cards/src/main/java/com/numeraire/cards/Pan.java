package com.numeraire.cards;

import java.util.Objects;

/**
 * A primary account number: the long number on a card, with its Luhn check digit.
 *
 * <p>The Luhn digit catches every single mistyped digit and almost every transposition of adjacent
 * ones, which is what it was designed for in 1954 and still does. What it is not is any kind of
 * security: computing a valid PAN takes no effort, and a system treating "passes Luhn" as "is a real
 * card" is checking that the number was typed correctly, nothing more.
 *
 * <p>The value is held in full because authorisation needs it, and it never reaches a log, a
 * message or a {@code toString} unmasked. PCI DSS permits the first six and last four to be
 * displayed and nothing between them, and the reason to obey that here rather than at the edge is
 * that an accidental {@code toString} on an exception path is exactly how full PANs end up in a log
 * aggregator that was never in scope for an audit.
 */
public final class Pan {

    private final String digits;

    private Pan(String digits) {
        this.digits = digits;
    }

    public static Pan of(String raw) {
        Objects.requireNonNull(raw, "raw");
        String digits = strip(raw);
        if (!isValid(digits)) {
            throw new IllegalArgumentException("not a valid PAN: " + mask(digits));
        }
        return new Pan(digits);
    }

    /** Whether the number is the right length and its Luhn digit checks out. */
    public static boolean isValid(String raw) {
        if (raw == null) {
            return false;
        }
        String digits = strip(raw);
        if (digits.length() < 12 || digits.length() > 19) {
            return false;
        }
        for (int i = 0; i < digits.length(); i++) {
            char character = digits.charAt(i);
            if (character < '0' || character > '9') {
                return false;
            }
        }
        return luhnTotal(digits) % 10 == 0;
    }

    /**
     * The Luhn total: every second digit from the right doubled, and a doubled result over nine
     * reduced by adding its own digits.
     *
     * <p>The reduction is the step that gets dropped. Without it the check accepts roughly one wrong
     * number in ten, which is worse than no check at all because it looks like one.
     */
    private static int luhnTotal(String digits) {
        int sum = 0;
        boolean doubling = true;
        for (int i = digits.length() - 2; i >= 0; i--) {
            int digit = digits.charAt(i) - '0';
            if (doubling) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubling = !doubling;
        }
        return sum + (digits.charAt(digits.length() - 1) - '0');
    }

    /** The check digit that completes a partial number. Used to generate cards. */
    public static int checkDigitFor(String withoutCheckDigit) {
        int total = luhnTotal(withoutCheckDigit + "0");
        return (10 - (total % 10)) % 10;
    }

    /** Builds a valid PAN from a body, appending the digit that makes it check out. */
    public static Pan complete(String withoutCheckDigit) {
        return of(withoutCheckDigit + checkDigitFor(withoutCheckDigit));
    }

    // ------------------------------------------------------------------ parts

    /** The full number. Every caller of this is a place a PAN could escape, so there are few. */
    public String value() {
        return digits;
    }

    public int length() {
        return digits.length();
    }

    /** The issuer identification number: the first eight digits under the current standard. */
    public String bin() {
        return digits.substring(0, Math.min(8, digits.length()));
    }

    /** The first six, which is what most routing tables are still keyed on. */
    public String bin6() {
        return digits.substring(0, 6);
    }

    public String lastFour() {
        return digits.substring(digits.length() - 4);
    }

    public int checkDigit() {
        return digits.charAt(digits.length() - 1) - '0';
    }

    /** First six and last four, the most PCI DSS allows to be shown. */
    public String masked() {
        return mask(digits);
    }

    private static String mask(String digits) {
        if (digits.length() < 10) {
            return "*".repeat(Math.max(0, digits.length()));
        }
        return digits.substring(0, 6)
                + "*".repeat(digits.length() - 10)
                + digits.substring(digits.length() - 4);
    }

    private static String strip(String raw) {
        StringBuilder digits = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char character = raw.charAt(i);
            if (character != ' ' && character != '-') {
                digits.append(character);
            }
        }
        return digits.toString();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Pan pan && pan.digits.equals(digits);
    }

    @Override
    public int hashCode() {
        return digits.hashCode();
    }

    /** Masked. Always. This is the reason the class exists rather than a bare string. */
    @Override
    public String toString() {
        return masked();
    }
}
