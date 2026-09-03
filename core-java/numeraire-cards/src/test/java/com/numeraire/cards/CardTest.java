package com.numeraire.cards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.cards.iso8583.Iso8583Message;
import com.numeraire.cards.iso8583.Iso8583Spec;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CardTest {

    @Nested
    class TheLuhnCheck {

        @Test
        @DisplayName("the published test numbers all check out")
        void acceptsKnownNumbers() {
            // The numbers the card networks publish for testing. They are not real cards and they
            // are the standard vectors for the Luhn check.
            assertTrue(Pan.isValid("4111111111111111"), "Visa");
            assertTrue(Pan.isValid("4012888888881881"), "Visa");
            assertTrue(Pan.isValid("5555555555554444"), "Mastercard");
            assertTrue(Pan.isValid("5105105105105100"), "Mastercard");
            assertTrue(Pan.isValid("378282246310005"), "American Express");
            assertTrue(Pan.isValid("371449635398431"), "American Express");
            assertTrue(Pan.isValid("6011111111111117"), "Discover");
            assertTrue(Pan.isValid("30569309025904"), "Diners Club");
            assertTrue(Pan.isValid("3530111333300000"), "JCB");
        }

        @Test
        @DisplayName("it catches every single wrong digit")
        void catchesEveryWrongDigit() {
            String pan = "4111111111111111";
            for (int position = 0; position < pan.length(); position++) {
                for (int replacement = 0; replacement < 10; replacement++) {
                    if (pan.charAt(position) - '0' == replacement) {
                        continue;
                    }
                    String wrong = pan.substring(0, position)
                            + (char) ('0' + replacement) + pan.substring(position + 1);
                    assertFalse(Pan.isValid(wrong), "accepted " + wrong);
                }
            }
        }

        @Test
        @DisplayName("it catches transpositions, except 09 against 90")
        void catchesMostTranspositions() {
            // The one pair Luhn misses, and it is worth knowing rather than claiming perfection:
            // doubling 0 and doubling 9 give 0 and 9, so swapping them leaves the total unchanged.
            Random random = new Random(1954);
            int missed = 0;
            int tried = 0;

            for (int trial = 0; trial < 2_000; trial++) {
                StringBuilder body = new StringBuilder();
                for (int i = 0; i < 15; i++) {
                    body.append(random.nextInt(10));
                }
                String pan = Pan.complete(body.toString()).value();

                for (int position = 0; position < pan.length() - 1; position++) {
                    char left = pan.charAt(position);
                    char right = pan.charAt(position + 1);
                    if (left == right) {
                        continue;
                    }
                    tried++;
                    String swapped = pan.substring(0, position) + right + left
                            + pan.substring(position + 2);
                    if (Pan.isValid(swapped)) {
                        missed++;
                        assertTrue((left == '0' && right == '9') || (left == '9' && right == '0'),
                                "Luhn missed a transposition other than 0/9: " + left + right);
                    }
                }
            }
            assertTrue(tried > 0);
            assertTrue(missed < tried / 20, "missed " + missed + " of " + tried);
        }

        @Test
        @DisplayName("completing a number produces one that checks out")
        void completesNumbers() {
            for (int trial = 0; trial < 1_000; trial++) {
                String body = String.format("%015d", trial * 7919L);
                Pan pan = Pan.complete(body);
                assertTrue(Pan.isValid(pan.value()));
                assertEquals(16, pan.length());
            }
        }

        @Test
        @DisplayName("passing Luhn is not the same as being a real card")
        void luhnIsNotSecurity() {
            // Anyone can generate a valid PAN in a line of code. Treating "passes Luhn" as "is a
            // real card" is checking that the number was typed correctly and nothing more.
            assertTrue(Pan.isValid(Pan.complete("400000000000").value()));
        }
    }

    @Nested
    class PanHandling {

        @Test
        @DisplayName("the number never prints in full")
        void masksByDefault() {
            // The reason this is a class and not a string: an accidental toString on an exception
            // path is how full PANs reach a log aggregator that was never in an audit's scope.
            Pan pan = Pan.of("4111 1111 1111 1111");
            assertEquals("411111******1111", pan.toString());
            assertEquals("411111******1111", pan.masked());
            assertEquals("4111111111111111", pan.value(), "the full value is available deliberately");
        }

        @Test
        @DisplayName("spaces and dashes are accepted, because that is how people type them")
        void stripsFormatting() {
            assertEquals(Pan.of("4111111111111111"), Pan.of("4111-1111-1111-1111"));
            assertEquals(Pan.of("4111111111111111"), Pan.of("4111 1111 1111 1111"));
        }

        @Test
        @DisplayName("the parts come out")
        void exposesParts() {
            Pan pan = Pan.of("4111111111111111");
            assertEquals("411111", pan.bin6());
            assertEquals("41111111", pan.bin());
            assertEquals("1111", pan.lastFour());
            assertEquals(1, pan.checkDigit());
        }

        @Test
        @DisplayName("malformed numbers are refused, and the message does not leak the number")
        void refusesMalformed() {
            assertFalse(Pan.isValid("411111111111111"), "wrong Luhn digit for this length");
            assertFalse(Pan.isValid("41111"), "too short");
            assertFalse(Pan.isValid("4111a111111111111"));
            assertFalse(Pan.isValid(null));

            IllegalArgumentException refusal =
                    assertThrows(IllegalArgumentException.class, () -> Pan.of("4111111111111112"));
            assertFalse(refusal.getMessage().contains("4111111111111112"),
                    "the exception message must not carry the full number");
        }
    }

    @Nested
    class SchemeDetection {

        @Test
        @DisplayName("the global schemes are recognised")
        void detectsGlobalSchemes() {
            assertEquals(CardScheme.VISA, CardScheme.of(Pan.of("4111111111111111")));
            assertEquals(CardScheme.MASTERCARD, CardScheme.of(Pan.of("5555555555554444")));
            assertEquals(CardScheme.AMERICAN_EXPRESS, CardScheme.of(Pan.of("378282246310005")));
            assertEquals(CardScheme.DINERS_CLUB, CardScheme.of(Pan.of("30569309025904")));
            assertEquals(CardScheme.JCB, CardScheme.of(Pan.of("3530111333300000")));
            assertEquals(CardScheme.DISCOVER, CardScheme.of(Pan.of("6011111111111117")));
        }

        @Test
        @DisplayName("Mastercard's 2-series is recognised as well as the 5-series")
        void detectsTheTwoSeries() {
            // Mastercard opened 222100-272099 in 2017. A range check written only for 51-55 rejects
            // every card issued in the newer space.
            assertEquals(CardScheme.MASTERCARD, CardScheme.of(Pan.complete("222100000000000")));
            assertEquals(CardScheme.MASTERCARD, CardScheme.of(Pan.complete("272099000000000")));
            assertNotEquals(CardScheme.MASTERCARD, CardScheme.of(Pan.complete("272100000000000")));
        }

        @Test
        @DisplayName("Elo is detected before Visa, because its ranges sit inside Visa's")
        void checksBrazilianSchemesFirst() {
            // The bug this prevents: "starts with 4 means Visa" claims Elo cards and routes a
            // domestic transaction to a network that has never heard of it.
            assertEquals(CardScheme.ELO, CardScheme.of(Pan.complete("401178000000000")));
            assertEquals(CardScheme.ELO, CardScheme.of(Pan.complete("431274000000000")));
            assertEquals(CardScheme.ELO, CardScheme.of(Pan.complete("504175000000000")));
            assertEquals(CardScheme.VISA, CardScheme.of(Pan.complete("401177000000000")),
                    "a neighbouring range is still Visa");

            assertTrue(CardScheme.ELO.isDomesticBrazilian());
            assertFalse(CardScheme.VISA.isDomesticBrazilian());
        }

        @Test
        @DisplayName("American Express has a four-digit security code and everyone else has three")
        void securityCodeLengthVaries() {
            assertEquals(4, CardScheme.AMERICAN_EXPRESS.securityCodeLength());
            assertEquals(3, CardScheme.VISA.securityCodeLength());
            assertEquals(3, CardScheme.ELO.securityCodeLength());
        }

        @Test
        @DisplayName("an unrecognised range says so rather than guessing")
        void admitsWhenItDoesNotKnow() {
            assertEquals(CardScheme.UNKNOWN, CardScheme.of(Pan.complete("999999999999999")));
        }
    }

    @Nested
    class Iso8583 {

        private Iso8583Message authorisationRequest() {
            return new Iso8583Message("0100")
                    .set(2, "4111111111111111")
                    .set(3, "000000")
                    .set(4, "000000012550")
                    .set(7, "0310143200")
                    .set(11, "004711")
                    .set(12, "113200")
                    .set(13, "0310")
                    .set(14, "2812")
                    .set(18, "5812")
                    .set(22, "051")
                    .set(25, "00")
                    .set(41, "TERM0042")
                    .set(42, "MERCH000000001")
                    .set(43, "PADARIA AURORA        SAO PAULO  BR")
                    .set(49, "986");
        }

        @Test
        @DisplayName("a message packs and unpacks to itself")
        void roundTrips() {
            Iso8583Message original = authorisationRequest();
            Iso8583Message parsed = Iso8583Message.unpack(original.pack());

            assertEquals(original.mti(), parsed.mti());
            assertEquals(original.bitmapHex(), parsed.bitmapHex());
            assertEquals("4111111111111111", parsed.require(2));
            assertEquals("000000012550", parsed.require(4));
            assertEquals("986", parsed.require(49));
            assertEquals("TERM0042", parsed.require(41));
        }

        @Test
        @DisplayName("bit n means field n, counting from the most significant bit of the first byte")
        void bitmapNumbering() {
            // The classic ISO 8583 bug: get the direction wrong and the message still parses, with
            // every field attributed to the wrong number.
            Iso8583Message message = new Iso8583Message("0100").set(2, "4111111111111111");
            assertTrue(message.bitmapHex().startsWith("4"),
                    "field 2 is the second-most significant bit: " + message.bitmapHex());

            Iso8583Message third = new Iso8583Message("0100").set(3, "000000");
            assertTrue(third.bitmapHex().startsWith("2"), third.bitmapHex());

            Iso8583Message both = new Iso8583Message("0100")
                    .set(2, "4111111111111111").set(3, "000000");
            assertTrue(both.bitmapHex().startsWith("6"), both.bitmapHex());
        }

        @Test
        @DisplayName("a field above 64 forces a secondary bitmap and sets bit 1")
        void secondaryBitmap() {
            Iso8583Message message = authorisationRequest().set(102, "0001123456789");

            assertTrue(message.hasSecondaryBitmap());
            assertEquals(32, message.bitmapHex().length());
            assertTrue(Integer.parseInt(message.bitmapHex().substring(0, 1), 16) >= 8,
                    "bit 1 announces the secondary bitmap");

            Iso8583Message parsed = Iso8583Message.unpack(message.pack());
            assertEquals("0001123456789", parsed.require(102));
        }

        @Test
        @DisplayName("a variable field carries its own length, and the prefix is not part of it")
        void variableLengthFields() {
            // An LLVAR field declared as 19 occupies 21 characters on the wire. Forgetting the
            // prefix reads every subsequent field two characters out of place.
            Iso8583Message message = new Iso8583Message("0100").set(2, "4111111111111111");
            String packed = message.pack();

            assertTrue(packed.contains("164111111111111111"),
                    "sixteen digits announced as 16: " + packed);
            assertEquals(4 + 16 + 2 + 16, packed.length());
        }

        @Test
        @DisplayName("numeric fields pad left with zeros and text fields pad right with spaces")
        void paddingDirection() {
            // An amount is a number and a terminal identifier is a label. Swapping the directions
            // turns ten reais into a hundred million.
            Iso8583Message message = new Iso8583Message("0100").set(4, "1000").set(41, "T1");
            String packed = message.pack();

            assertTrue(packed.contains("000000001000"), "the amount is zero-filled on the left");
            assertTrue(packed.contains("T1      "), "the terminal is space-filled on the right");
        }

        @Test
        @DisplayName("the response type is the request's function digit plus one")
        void derivesTheResponseType() {
            assertEquals("0110", new Iso8583Message("0100").responseMti());
            assertEquals("0210", new Iso8583Message("0200").responseMti());
            assertEquals("0410", new Iso8583Message("0400").responseMti());
            assertEquals("0810", new Iso8583Message("0800").responseMti());
            assertThrows(IllegalStateException.class, () -> new Iso8583Message("0110").responseMti());
        }

        @Test
        @DisplayName("a truncated message is reported rather than half-parsed")
        void detectsTruncation() {
            String packed = authorisationRequest().pack();
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> Iso8583Message.unpack(packed.substring(0, packed.length() - 5)));
            assertTrue(refusal.getMessage().contains("remain"), refusal.getMessage());
        }

        @Test
        @DisplayName("trailing bytes the bitmap does not account for are an error")
        void detectsTrailingRubbish() {
            String packed = authorisationRequest().pack();
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> Iso8583Message.unpack(packed + "0000"));
            assertTrue(refusal.getMessage().contains("do not agree"), refusal.getMessage());
        }

        @Test
        @DisplayName("an undefined field cannot be parsed, and the message explains why")
        void refusesUndefinedFields() {
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> new Iso8583Message("0100").set(8, "x"));
            assertTrue(refusal.getMessage().contains("not defined"), refusal.getMessage());
            assertFalse(Iso8583Spec.isDefined(8));
            assertTrue(Iso8583Spec.isDefined(39));
        }

        @Test
        @DisplayName("the dump masks the PAN and the PIN block")
        void describeIsSafeToLog() {
            String dump = authorisationRequest().set(52, "1234567890ABCDEF").describe();

            assertFalse(dump.contains("4111111111111111"), "the PAN must not appear in full");
            assertFalse(dump.contains("1234567890ABCDEF"), "the PIN block must not appear");
            assertTrue(dump.contains("411111******1111"));
            assertTrue(dump.contains("Response code") || dump.contains("Currency code"));
        }

        @Test
        @DisplayName("a response carries the code the terminal acts on")
        void buildsAResponse() {
            Iso8583Message request = authorisationRequest();
            Iso8583Message response = new Iso8583Message(request.responseMti())
                    .set(2, request.require(2))
                    .set(3, request.require(3))
                    .set(4, request.require(4))
                    .set(11, request.require(11))
                    .set(38, "A1B2C3")
                    .set(39, "00")
                    .set(41, request.require(41));

            assertTrue(response.isResponse());
            assertFalse(response.isRequest());
            assertEquals("00", response.require(39));
            assertEquals(request.require(11), response.require(11),
                    "the trace number is what pairs a response with its request");

            assertEquals(response.pack(), Iso8583Message.unpack(response.pack()).pack());
        }
    }
}
