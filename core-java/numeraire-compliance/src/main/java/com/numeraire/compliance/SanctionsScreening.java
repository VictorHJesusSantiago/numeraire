package com.numeraire.compliance;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Screens the parties to a payment against a sanctions list.
 *
 * <p>The threshold is the whole design decision, and it is set from the asymmetry of the two
 * errors rather than from a wish to be accurate. Missing a real match means processing a payment
 * for a sanctioned party: a criminal offence, with personal liability. A false positive means a
 * payment stops and a person looks at it. So the threshold sits low, the alert rate is high on
 * purpose, and the review queue is staffed for it.
 *
 * <p>A system tuned to minimise total error is tuned wrongly, and it is the tuning a well-meaning
 * engineer arrives at without being told otherwise.
 *
 * <p><b>Screening is not only on the customer.</b> A payment has an originator, a beneficiary, both
 * of their banks, and often an intermediary; the sanctioned party can be any of them, and can be in
 * the free-text remittance information rather than a name field. Screening the beneficiary alone is
 * the commonest gap in a real programme.
 */
public final class SanctionsScreening {

    /**
     * The default threshold.
     *
     * <p>0.85 admits transliteration variants and typos while keeping the queue workable. It is a
     * starting point for tuning against a real list and a real customer base, not a constant with
     * any authority behind it.
     */
    public static final double DEFAULT_THRESHOLD = 0.85;

    private final List<SanctionedParty> list;
    private final double threshold;

    public SanctionsScreening(List<SanctionedParty> list) {
        this(list, DEFAULT_THRESHOLD);
    }

    public SanctionsScreening(List<SanctionedParty> list, double threshold) {
        this.list = List.copyOf(Objects.requireNonNull(list, "list"));
        if (threshold <= 0 || threshold > 1) {
            throw new IllegalArgumentException("a threshold is between 0 and 1: " + threshold);
        }
        this.threshold = threshold;
    }

    public double threshold() {
        return threshold;
    }

    public int listSize() {
        return list.size();
    }

    /** The same list at a different threshold, for tuning. */
    public SanctionsScreening at(double threshold) {
        return new SanctionsScreening(list, threshold);
    }

    /**
     * Screens one name, returning every entry that scores at or above the threshold.
     *
     * <p>Every entry rather than the best one. Two different sanctions programmes listing similar
     * names are two separate findings, and reporting only the strongest hides the second from the
     * reviewer and from the audit trail.
     */
    public List<ScreeningHit> screen(String name) {
        List<ScreeningHit> hits = new ArrayList<>();
        if (name == null || name.isBlank()) {
            return hits;
        }

        for (SanctionedParty party : list) {
            ScreeningHit best = null;
            for (String candidate : party.allNames()) {
                double score = NameMatcher.score(name, candidate);
                if (score >= threshold && (best == null || score > best.score())) {
                    best = new ScreeningHit(name, party, candidate, score);
                }
            }
            if (best != null) {
                hits.add(best);
            }
        }
        Collections.sort(hits);
        return hits;
    }

    /**
     * Screens every party to a payment, and the remittance text with them.
     *
     * <p>The remittance information is screened because a sanctioned party's name turns up there as
     * often as in a name field -- "payment on behalf of ..." -- and a programme that screens only
     * the structured fields misses it.
     */
    public List<ScreeningHit> screenPayment(
            String originator, String beneficiary, String originatorBank,
            String beneficiaryBank, String remittanceInformation) {
        List<ScreeningHit> hits = new ArrayList<>();
        for (String name : new String[] {
                originator, beneficiary, originatorBank, beneficiaryBank, remittanceInformation}) {
            hits.addAll(screen(name));
        }
        Collections.sort(hits);
        return hits;
    }

    /** Whether anything at all was found. A payment with hits does not proceed unreviewed. */
    public boolean isClear(String name) {
        return screen(name).isEmpty();
    }

    /**
     * How many names in a sample raise an alert.
     *
     * <p>The number a compliance team actually plans around: it decides how many reviewers are
     * needed, and it is how a threshold is chosen in practice rather than in theory.
     */
    public double falsePositiveRate(List<String> knownCleanNames) {
        if (knownCleanNames.isEmpty()) {
            return 0.0;
        }
        long alerted = knownCleanNames.stream().filter(name -> !screen(name).isEmpty()).count();
        return (double) alerted / knownCleanNames.size();
    }

    @Override
    public String toString() {
        return "SanctionsScreening[" + list.size() + " entries at " + threshold + "]";
    }
}
