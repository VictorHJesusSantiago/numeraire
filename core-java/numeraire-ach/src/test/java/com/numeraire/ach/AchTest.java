package com.numeraire.ach;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class AchTest {

    private static Money usd(String amount) {
        return Money.of(amount, Currencies.USD);
    }

    private static NachaFile payroll() {
        NachaFile.Batch batch = new NachaFile.Batch(
                SecCode.PPD,
                "AURORA BAKERY",
                "1234567890",
                "PAYROLL",
                LocalDate.of(2026, 3, 13),
                "021000021",
                List.of(
                        NachaFile.Entry.credit("121000248", "1234567890", usd("3200.00"),
                                "ANA RIBEIRO", "021000210000001"),
                        NachaFile.Entry.credit("011000015", "9876543210", usd("2850.50"),
                                "HANS MUELLER", "021000210000002"),
                        NachaFile.Entry.credit("021000021", "5555555555", usd("4100.25"),
                                "MARIA SANTOS", "021000210000003")));

        return NachaFile.builder()
                .destination("021000021", "CHASE")
                .origin("1234567890", "AURORA BAKERY")
                .creationDate(LocalDate.of(2026, 3, 11))
                .batch(batch)
                .build();
    }

    @Nested
    class TheFileFormat {

        @Test
        @DisplayName("every record is exactly 94 characters")
        void recordsAreFixedWidth() {
            for (String record : payroll().render()) {
                assertEquals(94, record.length(), "a record is " + record.length()
                        + " characters: " + record);
            }
        }

        @Test
        @DisplayName("the file is blocked to a multiple of ten records")
        void blockingFactorIsTen() {
            // A tape-era requirement nobody removed. An unblocked file is rejected by the operator
            // without being read, so the first anyone knows is a day's payroll not arriving.
            List<String> records = payroll().render();

            assertEquals(0, records.size() % 10,
                    "the file has " + records.size() + " records");
            assertTrue(records.size() >= 10);
            assertTrue(records.get(records.size() - 1).equals("9".repeat(94)),
                    "the padding is lines of ninety-four nines");
        }

        @Test
        @DisplayName("the records nest in the order the format requires")
        void recordsNestCorrectly() {
            List<String> records = payroll().render();
            List<Character> types = records.stream()
                    .map(record -> record.charAt(0))
                    .filter(type -> type != '9' || records.indexOf("9".repeat(94)) < 0)
                    .toList();

            assertEquals('1', records.get(0).charAt(0), "file header");
            assertEquals('5', records.get(1).charAt(0), "batch header");
            assertEquals('6', records.get(2).charAt(0), "entry detail");
            assertEquals('8', records.get(5).charAt(0), "batch control");
            assertEquals('9', records.get(6).charAt(0), "file control");
        }

        @Test
        @DisplayName("the entry hash is a truncated sum, not a checksum")
        void entryHashIsTruncated() {
            // It adds the first eight digits of every receiving routing number and keeps the low
            // ten digits. Computing it without the truncation produces a file every operator
            // rejects once the totals grow past ten digits.
            NachaFile file = payroll();

            long expected = (12100024L + 1100001L + 2100002L) % 10_000_000_000L;
            assertEquals(expected, file.entryHash());
            assertEquals(expected, file.batches().get(0).entryHash());
        }

        @Test
        @DisplayName("the hash truncation actually discards overflow")
        void truncationDiscardsOverflow() {
            // A file large enough to overflow ten digits. Without the modulus the control record
            // cannot hold the number and the file is malformed.
            List<NachaFile.Entry> many = new java.util.ArrayList<>();
            for (int i = 0; i < 2000; i++) {
                many.add(NachaFile.Entry.credit("121000248", "1234567890", usd("1.00"),
                        "NAME " + i, String.format("%015d", i)));
            }
            NachaFile.Batch batch = new NachaFile.Batch(SecCode.PPD, "BIG", "1234567890",
                    "PAYROLL", LocalDate.of(2026, 3, 13), "021000021", many);

            long raw = 12100024L * 2000;
            assertTrue(raw > 10_000_000_000L, "the sample must actually overflow");
            assertEquals(raw % 10_000_000_000L, batch.entryHash());
            assertTrue(batch.entryHash() < 10_000_000_000L);
        }

        @Test
        @DisplayName("the transaction code carries the direction, not the sign of the amount")
        void transactionCodeCarriesDirection() {
            // Reading the amount without the code turns every payroll credit into a collection.
            NachaFile.Entry credit = NachaFile.Entry.credit(
                    "121000248", "123", usd("100.00"), "X", "1");
            NachaFile.Entry debit = NachaFile.Entry.debit(
                    "121000248", "123", usd("100.00"), "X", "2");

            assertFalse(credit.isDebit());
            assertTrue(debit.isDebit());
            assertEquals(credit.amount(), debit.amount());

            assertThrows(IllegalArgumentException.class, () -> NachaFile.Entry.credit(
                    "121000248", "123", usd("-100.00"), "X", "3"));
        }

        @Test
        @DisplayName("the control totals are computed from the entries")
        void totalsAreDerived() {
            NachaFile file = payroll();

            assertEquals(usd("10150.75"), file.totalCredits());
            assertEquals(Money.zero(Currencies.USD), file.totalDebits());
            assertEquals(3, file.entryCount());
        }

        @Test
        @DisplayName("a rendered file verifies against its own control records")
        void verifies() {
            assertEquals(List.of(), NachaFile.verify(payroll().render()));
        }

        @Test
        @DisplayName("a tampered amount is caught by the control totals")
        void catchesTampering() {
            List<String> records = new java.util.ArrayList<>(payroll().render());
            String entry = records.get(2);
            records.set(2, entry.substring(0, 29) + "0000999999" + entry.substring(39));

            List<String> problems = NachaFile.verify(records);
            assertFalse(problems.isEmpty());
            assertTrue(problems.stream().anyMatch(problem -> problem.contains("credit total")),
                    problems.toString());
        }

        @Test
        @DisplayName("an unblocked file is reported before anything else is checked")
        void catchesUnblockedFiles() {
            List<String> records = new java.util.ArrayList<>(payroll().render());
            records.remove(records.size() - 1);

            List<String> problems = NachaFile.verify(records);
            assertTrue(problems.stream().anyMatch(problem -> problem.contains("multiple of 10")),
                    problems.toString());
        }

        @Test
        @DisplayName("a record of the wrong length stops the check")
        void catchesWrongLength() {
            List<String> problems = NachaFile.verify(List.of("too short"));
            assertEquals(1, problems.size());
            assertTrue(problems.get(0).contains("exactly 94"));
        }

        @Test
        @DisplayName("ACH settles in dollars and a nine-digit routing number is required")
        void enforcesTheBasics() {
            assertThrows(IllegalArgumentException.class, () -> NachaFile.Entry.credit(
                    "121000248", "123", Money.of("100.00", Currencies.EUR), "X", "1"));
            assertThrows(IllegalArgumentException.class, () -> NachaFile.Entry.credit(
                    "12100024", "123", usd("100.00"), "X", "1"));
        }

        @Test
        @DisplayName("a file or batch with nothing in it instructs nothing")
        void refusesEmptyFiles() {
            assertThrows(IllegalArgumentException.class, () -> new NachaFile.Batch(
                    SecCode.PPD, "X", "1", "PAYROLL", LocalDate.of(2026, 3, 13),
                    "021000021", List.of()));
            assertThrows(IllegalArgumentException.class, () -> NachaFile.builder()
                    .destination("021000021", "CHASE").origin("1234567890", "X").build());
        }
    }

    @Nested
    class Returns {

        @Test
        @DisplayName("a consumer unauthorised return has sixty days, not two")
        void theSixtyDayWindow() {
            // This is why ACH debits are not final money. An originator who ships goods on day
            // three against a consumer debit is exposed for another fifty-seven.
            assertEquals(ReturnCode.Window.SIXTY_CALENDAR_DAYS, ReturnCode.R10.window());
            assertEquals(60, ReturnCode.R10.window().days());
            assertTrue(ReturnCode.R10.isCustomerDispute());

            assertEquals(ReturnCode.Window.TWO_BANKING_DAYS, ReturnCode.R01.window());
            assertEquals(2, ReturnCode.R01.window().days());
            assertFalse(ReturnCode.R01.isCustomerDispute());
        }

        @Test
        @DisplayName("only insufficient and uncollected funds may be re-presented, twice")
        void representmentRules() {
            // Everything else needs a fresh authorisation, and re-presenting an R10 is how an
            // originator ends up in front of the scheme's enforcement.
            assertTrue(ReturnCode.R01.isWorthRetrying());
            assertTrue(ReturnCode.R09.isWorthRetrying());
            assertEquals(2, ReturnCode.R01.maximumRepresentments());

            assertFalse(ReturnCode.R02.isWorthRetrying());
            assertFalse(ReturnCode.R10.isWorthRetrying());
            assertEquals(0, ReturnCode.R10.maximumRepresentments());
        }

        @Test
        @DisplayName("an unfamiliar code is treated as a return, not as acceptance")
        void unknownCodesAreReturns() {
            // NACHA adds codes. An unknown one here is far more likely to be a return the table has
            // not caught up with than a success.
            assertTrue(ReturnCode.find("R99").isEmpty());
            assertTrue(ReturnCode.isReturn("R99"));
            assertFalse(ReturnCode.isReturn(""));
            assertFalse(ReturnCode.isReturn(null));
        }

        @Test
        @DisplayName("the codes look up by name, insensitive to case and padding")
        void lookup() {
            assertEquals(ReturnCode.R01, ReturnCode.find(" r01 ").orElseThrow());
            assertEquals("Insufficient funds", ReturnCode.R01.description());
        }
    }

    @Nested
    class EntryClasses {

        @Test
        @DisplayName("a consumer class carries the sixty-day window and a corporate one does not")
        void consumerAgainstCorporate() {
            // Sending a consumer debit under CCD to get the shorter window is a scheme violation
            // with its own return code, R05.
            assertTrue(SecCode.PPD.isConsumer());
            assertTrue(SecCode.WEB.isConsumer());
            assertTrue(SecCode.TEL.isConsumer());
            assertFalse(SecCode.CCD.isConsumer());
            assertFalse(SecCode.CTX.isConsumer());

            assertEquals(ReturnCode.Window.SIXTY_CALENDAR_DAYS,
                    SecCode.WEB.unauthorisedReturnWindow());
            assertEquals(ReturnCode.Window.TWO_BANKING_DAYS,
                    SecCode.CCD.unauthorisedReturnWindow());

            assertEquals(ReturnCode.Window.SIXTY_CALENDAR_DAYS, ReturnCode.R05.window());
        }

        @Test
        @DisplayName("internet-initiated entries carry an extra fraud obligation")
        void webRequiresFraudDetection() {
            // The code most fintech debits go out under, and the only one that obliges the
            // originator to run a commercially reasonable fraud detection system.
            assertTrue(SecCode.WEB.requiresFraudDetection());
            assertFalse(SecCode.PPD.requiresFraudDetection());
            assertFalse(SecCode.CCD.requiresFraudDetection());
        }

        @Test
        @DisplayName("each class says what the originator must be able to produce")
        void authorisationEvidence() {
            // A telephone originator with neither a recording nor a written confirmation loses
            // every dispute.
            assertTrue(SecCode.TEL.authorisationRequired().contains("recorded"));
            assertTrue(SecCode.WEB.authorisationRequired().contains("online"));
            assertTrue(SecCode.CCD.authorisationRequired().contains("agreement"));
        }
    }
}
