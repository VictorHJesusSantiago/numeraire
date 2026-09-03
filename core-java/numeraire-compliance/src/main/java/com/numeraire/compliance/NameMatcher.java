package com.numeraire.compliance;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * How closely two names match, for screening a payment against a sanctions list.
 *
 * <p>Exact matching does not work, and the reason is not sloppy data. A name written in Arabic,
 * Cyrillic or Chinese has no single correct Latin spelling: Mohammed, Muhammad, Mohamad and Mohamed
 * are the same name, and a sanctions list carries one of them while the payment carries another.
 * Word order varies, patronymics appear and disappear, and titles are attached or not.
 *
 * <p>So screening is fuzzy, and the tuning is not a technical preference. <b>The two errors are not
 * symmetric.</b> A missed match means processing a payment for a sanctioned party, which is a
 * criminal offence with personal liability for the officers of the bank. A false positive means a
 * payment stops and a human looks at it -- a cost, and an annoyed customer. So the threshold is set
 * low, the false-positive rate is high on purpose, and the alerts go into a queue that is staffed
 * accordingly. A system tuned to minimise total error is tuned wrongly.
 *
 * <p>Three measures are combined because each fails differently. Jaro-Winkler handles
 * transliteration and typos but is fooled by word order; token matching handles reordering and
 * missing middle names but not spelling; the edit distance catches the rest. The score taken is the
 * highest of the three, because a match by any route is a match.
 */
public final class NameMatcher {

    private NameMatcher() {
    }

    /**
     * A score from 0 to 1, where 1 is the same name.
     *
     * <p>The maximum of the three measures rather than the average. Averaging pulls a real match
     * down when one measure fails on it -- a reordered name scores near 1 on tokens and poorly on
     * Jaro-Winkler, and the average lands under any sensible threshold.
     */
    public static double score(String left, String right) {
        String a = normalise(left);
        String b = normalise(right);

        if (a.isEmpty() || b.isEmpty()) {
            return 0.0;
        }
        if (a.equals(b)) {
            return 1.0;
        }

        double jaroWinkler = jaroWinkler(a, b);
        double tokens = tokenScore(a, b);
        double edit = 1.0 - ((double) levenshtein(a, b) / Math.max(a.length(), b.length()));

        return Math.max(jaroWinkler, Math.max(tokens, edit));
    }

    /**
     * Strips accents, punctuation and case, and collapses whitespace.
     *
     * <p>Transliteration is what makes this necessary rather than tidy: JOSÉ and JOSE are the same
     * person, and a list that carries one and a payment that carries the other must still meet.
     */
    public static String normalise(String name) {
        if (name == null) {
            return "";
        }
        String withoutAccents = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("[^\\p{ASCII}]", "");

        StringBuilder cleaned = new StringBuilder(withoutAccents.length());
        boolean lastWasSpace = true;
        for (int i = 0; i < withoutAccents.length(); i++) {
            char character = Character.toUpperCase(withoutAccents.charAt(i));
            if (Character.isLetterOrDigit(character)) {
                cleaned.append(character);
                lastWasSpace = false;
            } else if (character == '\'') {
                // An apostrophe joins rather than separates: O'BRIEN and OBRIEN are one word
                // written two ways, and splitting produces the token O, which matches everything
                // and identifies nothing. A comma or a full stop does separate -- "SILVA, JOAO" is
                // two names -- so only the apostrophe is treated this way.
                lastWasSpace = false;
            } else if (!lastWasSpace) {
                cleaned.append(' ');
                lastWasSpace = true;
            }
        }
        return cleaned.toString().strip();
    }

    /**
     * Jaro-Winkler similarity: good at transliteration and typos, blind to word order.
     *
     * <p>The Winkler part boosts strings sharing a prefix, which is right for surnames and is why
     * it beats plain Jaro on name data.
     */
    public static double jaroWinkler(String left, String right) {
        double jaro = jaro(left, right);
        if (jaro < 0.7) {
            // Below this the boost is not applied; a weak match should not be talked up.
            return jaro;
        }
        int prefix = 0;
        int limit = Math.min(4, Math.min(left.length(), right.length()));
        while (prefix < limit && left.charAt(prefix) == right.charAt(prefix)) {
            prefix++;
        }
        return jaro + prefix * 0.1 * (1 - jaro);
    }

    static double jaro(String left, String right) {
        if (left.equals(right)) {
            return 1.0;
        }
        int matchWindow = Math.max(left.length(), right.length()) / 2 - 1;
        if (matchWindow < 0) {
            matchWindow = 0;
        }

        boolean[] leftMatched = new boolean[left.length()];
        boolean[] rightMatched = new boolean[right.length()];
        int matches = 0;

        for (int i = 0; i < left.length(); i++) {
            int from = Math.max(0, i - matchWindow);
            int to = Math.min(right.length(), i + matchWindow + 1);
            for (int j = from; j < to; j++) {
                if (rightMatched[j] || left.charAt(i) != right.charAt(j)) {
                    continue;
                }
                leftMatched[i] = true;
                rightMatched[j] = true;
                matches++;
                break;
            }
        }
        if (matches == 0) {
            return 0.0;
        }

        int transpositions = 0;
        int position = 0;
        for (int i = 0; i < left.length(); i++) {
            if (!leftMatched[i]) {
                continue;
            }
            while (!rightMatched[position]) {
                position++;
            }
            if (left.charAt(i) != right.charAt(position)) {
                transpositions++;
            }
            position++;
        }

        double half = transpositions / 2.0;
        return ((double) matches / left.length()
                + (double) matches / right.length()
                + (matches - half) / matches) / 3.0;
    }

    /**
     * How many of the shorter name's words appear in the longer one.
     *
     * <p>This is what catches reordering and missing middle names: "SILVA, JOAO CARLOS" against
     * "JOAO SILVA" scores well here and badly on every character measure. Scoring against the
     * shorter name rather than the union is deliberate -- a sanctions entry of two words fully
     * contained in a five-word customer name is a hit worth reviewing, not a 40 percent match.
     */
    public static double tokenScore(String left, String right) {
        Set<String> leftTokens = tokens(left);
        Set<String> rightTokens = tokens(right);
        if (leftTokens.isEmpty() || rightTokens.isEmpty()) {
            return 0.0;
        }

        Set<String> smaller = leftTokens.size() <= rightTokens.size() ? leftTokens : rightTokens;
        Set<String> larger = smaller == leftTokens ? rightTokens : leftTokens;

        double matched = 0;
        for (String token : smaller) {
            if (larger.contains(token)) {
                matched += 1.0;
                continue;
            }
            // A token that nearly matches still counts, partially. Transliteration varies within a
            // word as well as between names.
            double best = 0;
            for (String candidate : larger) {
                best = Math.max(best, jaroWinkler(token, candidate));
            }
            if (best >= 0.9) {
                matched += best;
            }
        }
        return matched / smaller.size();
    }

    private static Set<String> tokens(String name) {
        Set<String> tokens = new LinkedHashSet<>();
        for (String token : name.split(" ")) {
            if (!token.isEmpty() && !isNoise(token)) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    /**
     * Particles and titles that carry no identifying information.
     *
     * <p>Dropping them matters in both directions: they inflate a token score when both names have
     * them, and they depress it when only one does. "MR JOAO DA SILVA" and "JOAO SILVA" are the
     * same person.
     */
    private static boolean isNoise(String token) {
        return switch (token) {
            case "DA", "DE", "DO", "DAS", "DOS", "E", "Y", "VAN", "VON", "DER", "DEN", "AL",
                 "BIN", "IBN", "MR", "MRS", "MS", "DR", "SR", "JR", "LTDA", "SA", "ME", "EPP",
                 "LTD", "INC", "CORP", "LLC", "GMBH", "BV", "NV", "SARL", "SPA" -> true;
            default -> false;
        };
    }

    /** Edit distance, computed with a rolling row so a long name does not allocate a matrix. */
    public static int levenshtein(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];

        for (int j = 0; j <= right.length(); j++) {
            previous[j] = j;
        }

        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(
                        Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }

    /** The name with its words in a fixed order, for indexing a list. */
    public static String canonicalTokens(String name) {
        List<String> sorted = new ArrayList<>(tokens(normalise(name)));
        sorted.sort(String::compareTo);
        return String.join(" ", sorted);
    }

    /** Splits a name into its words, normalised and with the noise removed. */
    public static List<String> significantTokens(String name) {
        return new ArrayList<>(tokens(normalise(name)));
    }

    static List<String> asList(String... values) {
        return Arrays.asList(values);
    }
}
