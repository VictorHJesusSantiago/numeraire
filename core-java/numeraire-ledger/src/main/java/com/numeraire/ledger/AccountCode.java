package com.numeraire.ledger;

import java.util.Objects;

/**
 * The identifier of a ledger account, dotted and hierarchical: {@code 1.1.2.customer-deposits}.
 *
 * <p>The hierarchy is not decoration. A trial balance rolls up by prefix, a regulatory return asks
 * for the total of everything under 1.1, and a control account is the sum of its children. Encoding
 * that in the code means the roll-up is a string operation rather than a table nobody maintains.
 *
 * <p>Codes are compared exactly and case-sensitively. Two accounts differing only in case would
 * reconcile to zero individually and appear twice in every report.
 */
public record AccountCode(String value) implements Comparable<AccountCode> {

    public AccountCode {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("an account code cannot be blank");
        }
        if (value.startsWith(".") || value.endsWith(".") || value.contains("..")) {
            throw new IllegalArgumentException("a malformed account code: " + value);
        }
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            boolean allowed = Character.isLetterOrDigit(character)
                    || character == '.' || character == '-' || character == '_';
            if (!allowed) {
                throw new IllegalArgumentException("an account code may not contain '"
                        + character + "': " + value);
            }
        }
    }

    public static AccountCode of(String value) {
        return new AccountCode(value);
    }

    /** The segments, outermost first. */
    public String[] segments() {
        return value.split(java.util.regex.Pattern.quote("."));
    }

    public int depth() {
        return segments().length;
    }

    /** The account this one rolls up into, or empty at the top. */
    public java.util.Optional<AccountCode> parent() {
        int lastDot = value.lastIndexOf('.');
        return lastDot < 0
                ? java.util.Optional.empty()
                : java.util.Optional.of(new AccountCode(value.substring(0, lastDot)));
    }

    /**
     * Whether this account rolls up into the given one.
     *
     * <p>The check is on whole segments. A plain {@code startsWith} would report 1.10 as being
     * under 1.1, which silently double-counts a branch of the tree in every roll-up.
     */
    public boolean isUnder(AccountCode ancestor) {
        return value.startsWith(ancestor.value + ".");
    }

    public boolean isUnderOrEqualTo(AccountCode ancestor) {
        return equals(ancestor) || isUnder(ancestor);
    }

    /** A child of this account. */
    public AccountCode child(String segment) {
        return new AccountCode(value + "." + segment);
    }

    @Override
    public int compareTo(AccountCode other) {
        return value.compareTo(other.value);
    }

    @Override
    public String toString() {
        return value;
    }
}
