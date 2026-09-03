package com.numeraire.compliance;

import java.util.Objects;

/**
 * A possible match between a payment party and a sanctions entry.
 *
 * <p>It carries the name that matched rather than only the entry, because a hit on an alias reads
 * very differently from a hit on the primary name -- and the reviewer needs to see which one to
 * decide in seconds rather than minutes.
 */
public record ScreeningHit(
        String screenedName,
        SanctionedParty party,
        String matchedName,
        double score) implements Comparable<ScreeningHit> {

    public ScreeningHit {
        Objects.requireNonNull(screenedName, "screenedName");
        Objects.requireNonNull(party, "party");
        Objects.requireNonNull(matchedName, "matchedName");
    }

    /** Whether the match was on an alias rather than the listed primary name. */
    public boolean isAliasMatch() {
        return !matchedName.equals(party.primaryName());
    }

    /** An exact match after normalisation: nothing to review, the payment stops. */
    public boolean isExact() {
        return score >= 0.9999;
    }

    /** Strongest first, which is the order a review queue is worked in. */
    @Override
    public int compareTo(ScreeningHit other) {
        return Double.compare(other.score, score);
    }

    @Override
    public String toString() {
        return String.format("%.3f  %s ~ %s%s",
                score, screenedName, matchedName,
                isAliasMatch() ? " (alias of " + party.primaryName() + ")" : "");
    }
}
