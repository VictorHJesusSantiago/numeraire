package com.numeraire.common.document;

import java.util.Objects;

/**
 * A BIC, the SWIFT code identifying an institution: eight characters, or eleven with a branch.
 *
 * <p>An eight-character BIC means the head office, and a receiving system is required to treat it
 * as though XXX had been supplied for the branch. Storing the two forms as different strings makes
 * the same bank look like two counterparties, which breaks limit checks and netting, so the
 * eleven-character form is canonical here and the branch is compared explicitly.
 *
 * <p>Character eight carries a convention worth honouring: a 0 marks a test-and-training code that
 * must never reach a production payment, and a 1 marks a passive participant that cannot receive
 * traffic. Both are checked at the edge rather than discovered when a payment is rejected.
 */
public record Bic(String institution, String country, String location, String branch) {

    public Bic {
        Objects.requireNonNull(institution, "institution");
        Objects.requireNonNull(country, "country");
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(branch, "branch");
    }

    public static Bic of(String raw) {
        Objects.requireNonNull(raw, "raw");
        String value = raw.replace(" ", "").toUpperCase();
        if (!isValid(value)) {
            throw new IllegalArgumentException("not a valid BIC: " + raw);
        }
        return new Bic(
                value.substring(0, 4),
                value.substring(4, 6),
                value.substring(6, 8),
                value.length() == 11 ? value.substring(8) : "XXX");
    }

    public static boolean isValid(String raw) {
        if (raw == null) {
            return false;
        }
        String value = raw.replace(" ", "").toUpperCase();
        if (value.length() != 8 && value.length() != 11) {
            return false;
        }
        for (int i = 0; i < 6; i++) {
            char character = value.charAt(i);
            if (character < 'A' || character > 'Z') {
                return false;
            }
        }
        for (int i = 6; i < value.length(); i++) {
            char character = value.charAt(i);
            boolean alphanumeric = (character >= '0' && character <= '9')
                    || (character >= 'A' && character <= 'Z');
            if (!alphanumeric) {
                return false;
            }
        }
        return true;
    }

    /** The eleven-character form, which is what is stored and compared. */
    public String value() {
        return institution + country + location + branch;
    }

    /** The eight-character form, for counterparties that reject an explicit XXX. */
    public String headOffice() {
        return institution + country + location;
    }

    public boolean isHeadOffice() {
        return branch.equals("XXX");
    }

    /** A test-and-training code. It must never appear on a live payment. */
    public boolean isTestCode() {
        return location.charAt(1) == '0';
    }

    /** A passive participant: connected to the network but not able to receive traffic. */
    public boolean isPassive() {
        return location.charAt(1) == '1';
    }

    /** Whether the institution is reachable for live payments at all. */
    public boolean isReachable() {
        return !isTestCode() && !isPassive();
    }

    public boolean sameInstitutionAs(Bic other) {
        return institution.equals(other.institution) && country.equals(other.country);
    }

    @Override
    public String toString() {
        return value();
    }
}
