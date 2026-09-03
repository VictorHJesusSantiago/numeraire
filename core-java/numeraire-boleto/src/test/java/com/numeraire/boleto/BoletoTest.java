package com.numeraire.boleto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class BoletoTest {

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static Barcode sample() {
        return Barcode.of("341", DueDateFactor.of(LocalDate.of(2026, 3, 10)),
                brl("1234.56"), "1234567890123456789012345");
    }

    @Nested
    class TheDueDateFactor {

        @Test
        @DisplayName("it matches both of the dates the specification pins")
        void matchesTheAnchors() {
            // Factor 1000 is 3 July 2000 and factor 9999 was 21 February 2025. Those two fix the
            // epoch and the cycle between them; everything else follows.
            assertEquals(1000, DueDateFactor.of(LocalDate.of(2000, 7, 3)).value());
            assertEquals(9999, DueDateFactor.of(LocalDate.of(2025, 2, 21)).value());
        }

        @Test
        @DisplayName("it rolls over to 1000, not to 0")
        void rollsOverToOneThousand() {
            // 22 February 2025 was the day it happened. Zero is not available: four zeros in that
            // position mean a boleto with no due date at all.
            assertEquals(1000, DueDateFactor.of(LocalDate.of(2025, 2, 22)).value());
            assertEquals(1001, DueDateFactor.of(LocalDate.of(2025, 2, 23)).value());
        }

        @Test
        @DisplayName("after the rollover a factor no longer identifies a date on its own")
        void isAmbiguousAcrossCycles() {
            // The cost of four digits. 1000 is two real dates twenty-five years apart, and nothing
            // in the barcode distinguishes them.
            DueDateFactor factor = DueDateFactor.of(LocalDate.of(2025, 2, 22));
            assertEquals(factor, DueDateFactor.of(LocalDate.of(2000, 7, 3)));

            assertEquals(LocalDate.of(2025, 2, 22),
                    factor.toDueDate(LocalDate.of(2025, 3, 1)));
            assertEquals(LocalDate.of(2000, 7, 3),
                    factor.toDueDate(LocalDate.of(2000, 7, 10)));
        }

        @Test
        @DisplayName("a boleto issued today is not read as being due in the year 2000")
        void resolvesTheCurrentCycle() {
            // The bug this guards against: date = epoch + factor, with no cycle, made every boleto
            // issued after February 2025 look twenty-five years overdue.
            LocalDate due = LocalDate.of(2026, 3, 10);
            DueDateFactor factor = DueDateFactor.of(due);

            assertEquals(1381, factor.value());
            assertEquals(due, factor.toDueDate(LocalDate.of(2026, 3, 1)));
            assertNotEquals(LocalDate.of(2001, 4, 20), factor.toDueDate(LocalDate.of(2026, 3, 1)));
        }

        @Test
        @DisplayName("every date for the next twenty years round-trips")
        void roundTripsAcrossTheCycle() {
            for (LocalDate date = LocalDate.of(2025, 3, 1);
                    date.isBefore(LocalDate.of(2045, 1, 1));
                    date = date.plusDays(1)) {
                DueDateFactor factor = DueDateFactor.of(date);
                assertEquals(date, factor.toDueDate(date),
                        "round trip failed for " + date + " (factor " + factor + ")");
            }
        }

        @Test
        @DisplayName("four zeros mean no due date, and asking for one throws")
        void zeroMeansNoDueDate() {
            DueDateFactor none = DueDateFactor.none();
            assertFalse(none.hasDueDate());
            assertEquals("0000", none.digits());
            assertThrows(IllegalStateException.class, () -> none.toDueDate(LocalDate.now()));
        }
    }

    @Nested
    class BarcodeDigits {

        @Test
        @DisplayName("the general digit is modulo eleven with the exceptional remainders mapped to 1")
        void generalDigitHandlesExceptions() {
            // 0, 10 and 11 all become 1. Writing 11 - remainder without the exception produces
            // values that are not digits, and mapping them to 0 produces a barcode every bank
            // rejects.
            Random random = new Random(11);
            boolean sawException = false;

            for (int trial = 0; trial < 20_000; trial++) {
                StringBuilder body = new StringBuilder(43);
                for (int i = 0; i < 43; i++) {
                    body.append(random.nextInt(10));
                }
                int digit = CheckDigits.barcodeGeneral(body.toString());
                assertTrue(digit >= 1 && digit <= 9,
                        "the general digit must be a single digit, got " + digit);

                int sum = 0;
                int weight = 2;
                for (int i = 42; i >= 0; i--) {
                    sum += (body.charAt(i) - '0') * weight;
                    weight = weight == 9 ? 2 : weight + 1;
                }
                int raw = 11 - (sum % 11);
                if (raw == 0 || raw == 10 || raw == 11) {
                    sawException = true;
                    assertEquals(1, digit, "an exceptional remainder must map to 1");
                }
            }
            assertTrue(sawException, "the exceptional branch was never exercised");
        }

        @Test
        @DisplayName("a barcode with a wrong digit is refused when it is constructed")
        void refusesCorruptedBarcodes() {
            Barcode barcode = sample();
            String digits = barcode.digits();

            char wrong = digits.charAt(4) == '9' ? '1' : (char) (digits.charAt(4) + 1);
            String corrupted = digits.substring(0, 4) + wrong + digits.substring(5);

            IllegalArgumentException refusal =
                    assertThrows(IllegalArgumentException.class, () -> new Barcode(corrupted));
            assertTrue(refusal.getMessage().contains("misread"), refusal.getMessage());
        }

        @Test
        @DisplayName("the modulo eleven digit catches a change anywhere in the barcode")
        void catchesChangesAnywhere() {
            String digits = sample().digits();
            int caught = 0;
            int tried = 0;

            for (int position = 0; position < 44; position++) {
                if (position == 4) {
                    continue;
                }
                for (int replacement = 0; replacement < 10; replacement++) {
                    if (digits.charAt(position) - '0' == replacement) {
                        continue;
                    }
                    tried++;
                    String altered = digits.substring(0, position)
                            + (char) ('0' + replacement) + digits.substring(position + 1);
                    try {
                        new Barcode(altered);
                    } catch (IllegalArgumentException refused) {
                        caught++;
                    }
                }
            }
            // Modulo eleven with the exceptional remainders collapsed onto 1 does not catch quite
            // everything, and saying so is more useful than asserting a perfection it does not have.
            assertTrue(caught > tried * 0.9,
                    "caught " + caught + " of " + tried + " single-digit changes");
        }

        @Test
        @DisplayName("the parts come back out where they went in")
        void exposesItsFields() {
            Barcode barcode = sample();

            assertEquals("341", barcode.bankCode());
            assertEquals("9", barcode.currencyCode());
            assertEquals(brl("1234.56"), barcode.amount());
            assertEquals("1234567890123456789012345", barcode.freeField());
            assertEquals(LocalDate.of(2026, 3, 10),
                    barcode.dueDateFactor().toDueDate(LocalDate.of(2026, 3, 1)));
        }

        @Test
        @DisplayName("the ten-digit amount field caps the boleto at 99,999,999.99")
        void enforcesTheAmountLimit() {
            assertThrows(IllegalArgumentException.class, () -> Barcode.of("341",
                    DueDateFactor.of(LocalDate.of(2026, 3, 10)),
                    brl("100000000.00"), "1234567890123456789012345"));

            Barcode largest = Barcode.of("341", DueDateFactor.of(LocalDate.of(2026, 3, 10)),
                    brl("99999999.99"), "1234567890123456789012345");
            assertEquals(brl("99999999.99"), largest.amount());
        }

        @Test
        @DisplayName("a zero amount means the payer enters one")
        void amountIsOptional() {
            Barcode open = Barcode.of("341", DueDateFactor.of(LocalDate.of(2026, 3, 10)),
                    Money.zero(Currencies.BRL), "1234567890123456789012345");
            assertFalse(open.hasAmount());
        }

        @Test
        @DisplayName("malformed input is refused")
        void refusesMalformed() {
            assertThrows(IllegalArgumentException.class, () -> new Barcode("123"));
            assertThrows(IllegalArgumentException.class,
                    () -> Barcode.of("34", DueDateFactor.none(), brl("1.00"), "1".repeat(25)));
            assertThrows(IllegalArgumentException.class,
                    () -> Barcode.of("341", DueDateFactor.none(), brl("1.00"), "1".repeat(24)));
            assertThrows(IllegalArgumentException.class, () -> Barcode.of("341",
                    DueDateFactor.none(), Money.major(1, Currencies.USD), "1".repeat(25)));
        }
    }

    @Nested
    class TheTypedLine {

        @Test
        @DisplayName("the barcode and the typed line round-trip through each other")
        void roundTrips() {
            // The rearrangement is the whole difficulty: the free field is broken across the first
            // three fields while the factor and the amount move to the end.
            Barcode original = sample();
            LinhaDigitavel line = original.toLinhaDigitavel();

            assertEquals(47, line.digits().length());
            assertEquals(original, line.toBarcode());
            assertEquals(original, LinhaDigitavel.parse(line.formatted()).toBarcode());
        }

        @Test
        @DisplayName("a thousand random boletos all round-trip")
        void roundTripsUnderRandomInput() {
            Random random = new Random(2026);
            for (int trial = 0; trial < 1_000; trial++) {
                StringBuilder free = new StringBuilder(25);
                for (int i = 0; i < 25; i++) {
                    free.append(random.nextInt(10));
                }
                Barcode barcode = Barcode.of(
                        String.format("%03d", random.nextInt(1000)),
                        DueDateFactor.of(LocalDate.of(2025, 3, 1).plusDays(random.nextInt(3000))),
                        Money.ofMinor(random.nextLong(9_999_999_999L), Currencies.BRL),
                        free.toString());

                assertEquals(barcode, barcode.toLinhaDigitavel().toBarcode());
            }
        }

        @Test
        @DisplayName("reading the line in place rather than rearranging it gives a different code")
        void theRearrangementIsNotASplit() {
            // The commonest boleto bug. If the line could simply be read left to right, the first
            // 44 digits of it would be the barcode -- and they are not.
            Barcode barcode = sample();
            String line = barcode.toLinhaDigitavel().digits();

            assertNotEquals(barcode.digits(), line.substring(0, 44));
        }

        @Test
        @DisplayName("each field carries its own check digit, so a mistyped field is caught")
        void catchesAMistypedField() {
            LinhaDigitavel line = sample().toLinhaDigitavel();
            assertTrue(line.checkDigitsAreValid());

            String digits = line.digits();
            char wrong = digits.charAt(15) == '9' ? '0' : (char) (digits.charAt(15) + 1);
            LinhaDigitavel mistyped =
                    LinhaDigitavel.parse(digits.substring(0, 15) + wrong + digits.substring(16));

            assertFalse(mistyped.checkDigitsAreValid());
            assertThrows(IllegalArgumentException.class, mistyped::toBarcode);
        }

        @Test
        @DisplayName("it prints the way it is printed on a bill")
        void formats() {
            String formatted = sample().toLinhaDigitavel().formatted();
            assertEquals(54, formatted.length());
            assertEquals(4, formatted.chars().filter(character -> character == ' ').count());
            assertEquals(3, formatted.chars().filter(character -> character == '.').count());
        }

        @Test
        @DisplayName("a 48-digit code is a utility bill, and the message says so")
        void rejectsConcessionariaCodes() {
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> LinhaDigitavel.parse("8".repeat(48)));
            assertTrue(refusal.getMessage().contains("concessionaria"), refusal.getMessage());
        }
    }
}
