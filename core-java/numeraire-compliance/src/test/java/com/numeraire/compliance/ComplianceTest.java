package com.numeraire.compliance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ComplianceTest {

    /**
     * Invented entries. Real sanctions data is published by OFAC, the EU and the UN and is not
     * reproduced here: the names are of real people, and putting them in a portfolio repository
     * would be both a licensing question and a defamation one. The behaviour under test is the
     * matching, which does not care whose names it is given.
     */
    private static final List<SanctionedParty> LIST = List.of(
            SanctionedParty.individual("SDN-1001", "TEST-PROG", "MOHAMMED AL RASHID",
                    "MUHAMMAD AL-RASHID", "M. ALRASHID"),
            SanctionedParty.individual("SDN-1002", "TEST-PROG", "JOAO CARLOS DA SILVA"),
            SanctionedParty.entity("SDN-2001", "TEST-PROG", "NORTHERN TRADING COMPANY LIMITED",
                    "NORTHERN TRADING CO LTD"),
            SanctionedParty.individual("SDN-1003", "OTHER-PROG", "YEVGENY PETROV",
                    "EVGENII PETROV"));

    private final SanctionsScreening screening = new SanctionsScreening(LIST);

    @Nested
    class Normalisation {

        @Test
        @DisplayName("accents and punctuation come off, because transliteration varies")
        void normalises() {
            assertEquals("JOSE DA SILVA", NameMatcher.normalise("José da Silva"));
            assertEquals("OBRIEN", NameMatcher.normalise("O'Brien"));
            assertEquals("JOAO CARLOS", NameMatcher.normalise("  João   Carlos  "));
            assertEquals("MULLER", NameMatcher.normalise("Müller"));
        }

        @Test
        @DisplayName("particles and company suffixes carry no identifying information")
        void dropsNoiseWords() {
            // They inflate a score when both names have them and depress it when only one does.
            assertEquals(List.of("JOAO", "SILVA"),
                    NameMatcher.significantTokens("Mr Joao da Silva"));
            assertEquals(List.of("NORTHERN", "TRADING"),
                    NameMatcher.significantTokens("Northern Trading Ltda"));
        }
    }

    @Nested
    class Matching {

        @Test
        @DisplayName("transliteration variants of the same name match")
        void matchesTransliterations() {
            // A name written in Arabic has no single correct Latin spelling. The list carries one
            // and the payment carries another.
            assertTrue(NameMatcher.score("MOHAMMED", "MUHAMMAD") > 0.8,
                    "got " + NameMatcher.score("MOHAMMED", "MUHAMMAD"));
            assertTrue(NameMatcher.score("MOHAMED ALI", "MOHAMMAD ALI") > 0.85);
            assertTrue(NameMatcher.score("YEVGENY", "EVGENII") > 0.7,
                    "got " + NameMatcher.score("YEVGENY", "EVGENII"));
        }

        @Test
        @DisplayName("a reordered name still matches, which no character measure alone achieves")
        void matchesReorderedNames() {
            // "SILVA, JOAO CARLOS" against "JOAO CARLOS DA SILVA" scores near 1 on tokens and
            // poorly on every character measure. This is why the score is the maximum rather than
            // the average -- averaging pulls a real match below any sensible threshold.
            double score = NameMatcher.score("SILVA, JOAO CARLOS", "JOAO CARLOS DA SILVA");
            assertTrue(score > 0.9, "got " + score);

            double jaroOnly = NameMatcher.jaroWinkler(
                    NameMatcher.normalise("SILVA JOAO CARLOS"),
                    NameMatcher.normalise("JOAO CARLOS DA SILVA"));
            assertTrue(jaroOnly < 0.8, "the character measure alone fails here: " + jaroOnly);
        }

        @Test
        @DisplayName("a missing middle name does not break the match")
        void toleratesMissingTokens() {
            assertTrue(NameMatcher.score("JOAO SILVA", "JOAO CARLOS DA SILVA") > 0.85,
                    "got " + NameMatcher.score("JOAO SILVA", "JOAO CARLOS DA SILVA"));
        }

        @Test
        @DisplayName("a single typo does not break the match")
        void toleratesTypos() {
            assertTrue(NameMatcher.score("JOAO CARLOS DA SILVA", "JOAO CARLOS DA SILVE") > 0.9);
            assertTrue(NameMatcher.score("PETROV", "PETROW") > 0.85);
        }

        @Test
        @DisplayName("genuinely different names score low")
        void rejectsDifferentNames() {
            assertTrue(NameMatcher.score("JOAO SILVA", "MARIA SANTOS") < 0.6,
                    "got " + NameMatcher.score("JOAO SILVA", "MARIA SANTOS"));
            assertTrue(NameMatcher.score("NORTHERN TRADING", "SOUTHERN MINING") < 0.7,
                    "got " + NameMatcher.score("NORTHERN TRADING", "SOUTHERN MINING"));
        }

        @Test
        @DisplayName("the edit distance is symmetric and zero for identical strings")
        void levenshteinBehaves() {
            assertEquals(0, NameMatcher.levenshtein("SILVA", "SILVA"));
            assertEquals(1, NameMatcher.levenshtein("SILVA", "SILVE"));
            assertEquals(NameMatcher.levenshtein("KITTEN", "SITTING"),
                    NameMatcher.levenshtein("SITTING", "KITTEN"));
            assertEquals(3, NameMatcher.levenshtein("KITTEN", "SITTING"));
        }

        @Test
        @DisplayName("scoring is symmetric")
        void scoringIsSymmetric() {
            String[] names = {"MOHAMMED AL RASHID", "JOAO SILVA", "NORTHERN TRADING CO",
                    "YEVGENY PETROV", "MARIA DOS SANTOS"};
            for (String left : names) {
                for (String right : names) {
                    assertEquals(NameMatcher.score(left, right), NameMatcher.score(right, left),
                            1e-9, left + " against " + right);
                }
            }
        }
    }

    @Nested
    class Screening {

        @Test
        @DisplayName("an exact match stops the payment")
        void catchesExactMatches() {
            List<ScreeningHit> hits = screening.screen("JOAO CARLOS DA SILVA");
            assertEquals(1, hits.size());
            assertTrue(hits.get(0).isExact());
            assertEquals("SDN-1002", hits.get(0).party().id());
            assertFalse(screening.isClear("JOAO CARLOS DA SILVA"));
        }

        @Test
        @DisplayName("a hit on an alias is reported as one")
        void reportsAliasMatches() {
            // A hit on an alias reads differently from one on the primary name, and the reviewer
            // needs to see which it was.
            List<ScreeningHit> hits = screening.screen("MUHAMMAD AL-RASHID");

            assertFalse(hits.isEmpty());
            ScreeningHit hit = hits.get(0);
            assertEquals("SDN-1001", hit.party().id());
            assertTrue(hit.isAliasMatch());
            assertEquals("MUHAMMAD AL-RASHID", hit.matchedName());
            assertEquals("MOHAMMED AL RASHID", hit.party().primaryName());
        }

        @Test
        @DisplayName("a transliteration the list does not carry as an alias still matches")
        void catchesUnlistedVariants() {
            // The point of fuzzy screening. The list has MOHAMMED and MUHAMMAD; a payment written
            // MOHAMAD is neither, and must still stop.
            assertFalse(screening.screen("MOHAMAD AL RASHID").isEmpty());
            assertFalse(screening.screen("NORTHERN TRADING COMPANY LTD").isEmpty());
        }

        @Test
        @DisplayName("every matching entry is reported, not only the strongest")
        void reportsEveryHit() {
            // Two programmes listing similar names are two findings. Reporting one hides the other
            // from the reviewer and from the audit trail.
            SanctionsScreening broad = new SanctionsScreening(List.of(
                    SanctionedParty.individual("A", "PROG-1", "IVAN PETROV"),
                    SanctionedParty.individual("B", "PROG-2", "IVAN PETROV")), 0.85);

            List<ScreeningHit> hits = broad.screen("IVAN PETROV");
            assertEquals(2, hits.size());
            assertEquals("PROG-1", hits.get(0).party().programme());
            assertEquals("PROG-2", hits.get(1).party().programme());
        }

        @Test
        @DisplayName("hits come back strongest first, which is how a queue is worked")
        void ordersByScore() {
            SanctionsScreening broad = new SanctionsScreening(LIST, 0.6);
            List<ScreeningHit> hits = broad.screen("JOAO CARLOS DA SILVA");

            for (int i = 1; i < hits.size(); i++) {
                assertTrue(hits.get(i - 1).score() >= hits.get(i).score());
            }
        }

        @Test
        @DisplayName("the remittance text is screened, not only the name fields")
        void screensTheRemittanceInformation() {
            // A sanctioned name turns up in free text as often as in a name field, and a programme
            // that screens only the structured fields misses it.
            List<ScreeningHit> hits = screening.screenPayment(
                    "ANA RIBEIRO", "HANS MUELLER", "ITAUBRSP", "COBADEFF",
                    "PAGAMENTO POR CONTA DE JOAO CARLOS DA SILVA");

            assertFalse(hits.isEmpty(), "the name in the free text must be found");
            assertEquals("SDN-1002", hits.get(0).party().id());
        }

        @Test
        @DisplayName("a clean payment produces nothing")
        void clearsCleanPayments() {
            assertTrue(screening.screenPayment(
                    "ANA RIBEIRO", "HANS MUELLER", "ITAUBRSP", "COBADEFF", "INVOICE 4471")
                    .isEmpty());
        }

        @Test
        @DisplayName("lowering the threshold catches more and costs more, in that order")
        void thresholdTradesRecallAgainstReview() {
            // The asymmetry that decides the tuning: a missed match is a criminal offence and a
            // false positive is a person's afternoon. So the threshold sits low on purpose.
            List<String> cleanNames = List.of(
                    "MARIA SANTOS", "PEDRO OLIVEIRA", "ANA RIBEIRO", "CARLOS MENDES",
                    "JULIANA COSTA", "RAFAEL ALMEIDA", "BEATRIZ ALVES", "LUCAS PEREIRA");

            double strictRate = screening.at(0.95).falsePositiveRate(cleanNames);
            double looseRate = screening.at(0.60).falsePositiveRate(cleanNames);

            assertTrue(looseRate >= strictRate,
                    "a lower threshold cannot alert on fewer names");
            assertTrue(screening.at(0.95).screen("MOHAMAD AL RASHID").isEmpty()
                            || !screening.at(0.60).screen("MOHAMAD AL RASHID").isEmpty(),
                    "and it is what catches the variant the strict setting misses");
        }

        @Test
        @DisplayName("a blank or missing name is not screened and is not an error")
        void handlesMissingNames() {
            assertTrue(screening.screen(null).isEmpty());
            assertTrue(screening.screen("").isEmpty());
            assertTrue(screening.screen("   ").isEmpty());
        }
    }
}
