package com.numeraire.swift;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SwiftTest {

    private static Mt103 sample() {
        return Mt103.builder()
                .from("ITAUBRSP")
                .to("DEUTDEFF")
                .reference("REF20260310001")
                .valueDate(LocalDate.of(2026, 3, 10))
                .amount(Money.of("1234.56", Currencies.USD))
                .orderingCustomer("/12345678901\nANA RIBEIRO\nSAO PAULO BR")
                .beneficiaryBank("COBADEFF")
                .beneficiary("/DE89370400440532013000\nHANS MUELLER\nFRANKFURT DE")
                .remittanceInformation("INVOICE 4471")
                .charges(Mt103.Charges.OUR)
                .build();
    }

    @Nested
    class Amounts {

        @Test
        @DisplayName("the decimal separator is a comma, always")
        void usesAComma() {
            // A parser using the platform locale reads 1234,56 as 1,234 in a country that groups
            // with commas -- a hundred times too small, and entirely plausible in a payment file.
            assertEquals("1234,56", SwiftAmount.of(Money.of("1234.56", Currencies.USD)).format());
        }

        @Test
        @DisplayName("the comma is there even when there are no decimals")
        void alwaysCarriesTheComma() {
            // One million yen is 1000000, and not 1000000. The trailing comma is mandatory.
            assertEquals("1000000,", SwiftAmount.of(Money.major(1_000_000, Currencies.JPY)).format());
            assertEquals("100,00", SwiftAmount.of(Money.major(100, Currencies.USD)).format());
        }

        @Test
        @DisplayName("there is no thousands separator")
        void hasNoGrouping() {
            assertEquals("9876543,21",
                    SwiftAmount.of(Money.of("9876543.21", Currencies.USD)).format());
        }

        @Test
        @DisplayName("a full stop is refused rather than read as a comma")
        void refusesTheWrongSeparator() {
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> SwiftAmount.parse("1234.56", Currencies.USD));
            assertTrue(refusal.getMessage().contains("comma"), refusal.getMessage());

            assertThrows(IllegalArgumentException.class,
                    () -> SwiftAmount.parse("1234", Currencies.USD));
            assertThrows(IllegalArgumentException.class,
                    () -> SwiftAmount.parse("1,234,56", Currencies.USD));
        }

        @Test
        @DisplayName("more decimals than the currency has is rejected, not rounded")
        void enforcesTheCurrencyScale() {
            // The network returns the payment days later rather than rounding it.
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> SwiftAmount.parse("1000,50", Currencies.JPY));
            assertTrue(refusal.getMessage().contains("decimal places"), refusal.getMessage());

            assertEquals(Money.major(1000, Currencies.JPY),
                    SwiftAmount.parse("1000,", Currencies.JPY).money());
        }

        @Test
        @DisplayName("field 32A round-trips through its date, currency and amount")
        void field32ARoundTrips() {
            String field = SwiftAmount.formatValueDateAmount(
                    LocalDate.of(2026, 3, 10), Money.of("1234.56", Currencies.USD));
            assertEquals("260310USD1234,56", field);

            SwiftAmount.ValueDateAmount parsed = SwiftAmount.parseValueDateAmount(field);
            assertEquals(LocalDate.of(2026, 3, 10), parsed.valueDate());
            assertEquals(Money.of("1234.56", Currencies.USD), parsed.amount());
        }

        @Test
        @DisplayName("an amount too long for the field is refused with the reason")
        void enforcesTheFieldLength() {
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> SwiftAmount.of(Money.of("99999999999999.99", Currencies.USD)).format());
            assertTrue(refusal.getMessage().contains("MT202"), refusal.getMessage());
        }
    }

    @Nested
    class Blocks {

        @Test
        @DisplayName("a message renders into the five-block format and reads back")
        void roundTrips() {
            Mt103 original = sample();
            String raw = original.render();

            assertTrue(raw.startsWith("{1:F01ITAUBRSPAXXX0000000000}"), raw);
            assertTrue(raw.contains("{2:I103DEUTDEFFAXXXN}"), raw);
            assertTrue(raw.contains("-}"), "block 4 must close with a lone hyphen");

            Mt103 parsed = Mt103.parse(raw);
            assertEquals(original.reference(), parsed.reference());
            assertEquals(original.amount(), parsed.amount());
            assertEquals(original.valueDate(), parsed.valueDate());
            assertEquals(original.charges(), parsed.charges());
            assertEquals(original.beneficiary(), parsed.beneficiary());
        }

        @Test
        @DisplayName("the terminal code goes inside the address, not on the end")
        void buildsTheLogicalTerminal() {
            // An eleven-character BIC does not simply drop in: the terminal code is inserted after
            // the eighth character and the branch follows it.
            assertEquals("ITAUBRSPAXXX", MtMessage.logicalTerminal("ITAUBRSP"));
            assertEquals("DEUTDEFFA500", MtMessage.logicalTerminal("DEUTDEFF500"));
            assertThrows(IllegalArgumentException.class, () -> MtMessage.logicalTerminal("ITAU"));
        }

        @Test
        @DisplayName("the sender and receiver come back out of the headers")
        void recoversTheParties() {
            MtMessage message = MtMessage.create("ITAUBRSP", "DEUTDEFF500", "103", 'N');
            assertEquals("ITAUBRSPXXX", message.senderBic());
            assertEquals("DEUTDEFF500", message.receiverBic());
            assertEquals("103", message.messageType());
        }

        @Test
        @DisplayName("nested braces in block 3 do not end the block early")
        void tracksNesting() {
            // Finding the closing brace with indexOf ends block 3 at the first inner one, and the
            // rest of the message is read as rubbish.
            MtMessage message = MtMessage.create("ITAUBRSP", "DEUTDEFF", "103", 'N')
                    .userHeader("108", "MYREF123")
                    .userHeader("111", "001")
                    .field("20", "REF1");

            MtMessage parsed = MtMessage.parse(message.render());
            assertEquals("REF1", parsed.requireField("20"));
            assertEquals("103", parsed.messageType());
        }

        @Test
        @DisplayName("a field spanning several lines stays one field")
        void parsesMultiLineFields() {
            // A beneficiary's name and address is four lines of field 59. Splitting on newlines
            // turns the second line into a field with no tag, and the address is lost.
            Mt103 parsed = Mt103.parse(sample().render());

            String beneficiary = parsed.beneficiary();
            assertTrue(beneficiary.contains("HANS MUELLER"), beneficiary);
            assertTrue(beneficiary.contains("FRANKFURT DE"), beneficiary);
            assertTrue(beneficiary.contains("DE89370400440532013000"), beneficiary);
            assertEquals(3, beneficiary.lines().count());
        }

        @Test
        @DisplayName("a message missing its headers is refused")
        void refusesMalformed() {
            assertThrows(IllegalArgumentException.class, () -> MtMessage.parse("{4:\r\n:20:X\r\n-}"));
            assertThrows(IllegalArgumentException.class,
                    () -> MtMessage.parse("{1:F01ITAUBRSPAXXX0000000000"));
        }
    }

    @Nested
    class Payments {

        @Test
        @DisplayName("field 71A decides whether the beneficiary receives the full amount")
        void chargesDecideWhatArrives() {
            // A payment sent SHA when the invoice expected OUR arrives short, and someone has to
            // work out why forty dollars are missing from a chain of three banks.
            assertTrue(sample().beneficiaryReceivesFullAmount());

            Mt103 shared = Mt103.builder()
                    .from("ITAUBRSP").to("DEUTDEFF")
                    .reference("REF2").valueDate(LocalDate.of(2026, 3, 10))
                    .amount(Money.of("1000.00", Currencies.USD))
                    .beneficiary("HANS MUELLER")
                    .charges(Mt103.Charges.SHA)
                    .build();

            assertFalse(shared.beneficiaryReceivesFullAmount());
            assertEquals(Mt103.Charges.SHA, shared.charges());
        }

        @Test
        @DisplayName("the reference obeys the network's slash rules")
        void enforcesReferenceRules() {
            // These are enforced by the network: a reference breaking them is rejected, not
            // truncated.
            Mt103.Builder builder = Mt103.builder();
            assertThrows(IllegalArgumentException.class, () -> builder.reference("/REF"));
            assertThrows(IllegalArgumentException.class, () -> builder.reference("REF/"));
            assertThrows(IllegalArgumentException.class, () -> builder.reference("RE//F"));
            assertThrows(IllegalArgumentException.class,
                    () -> builder.reference("THISREFERENCEISWAYTOOLONG"));
            builder.reference("REF-2026/0310");
        }

        @Test
        @DisplayName("the operation code and the message type are what they must be")
        void setsTheFixedFields() {
            Mt103 message = sample();
            assertEquals("CRED", message.message().requireField("23B"));
            assertEquals("103", message.message().messageType());
            assertEquals("INVOICE 4471", message.remittanceInformation().orElseThrow());
            assertEquals("COBADEFF", message.beneficiaryBank().orElseThrow());
        }

        @Test
        @DisplayName("a message of the wrong type is not an MT103")
        void refusesTheWrongType() {
            MtMessage mt202 = MtMessage.create("ITAUBRSP", "DEUTDEFF", "202", 'N')
                    .field("20", "REF1");
            IllegalArgumentException refusal =
                    assertThrows(IllegalArgumentException.class, () -> new Mt103(mt202));
            assertTrue(refusal.getMessage().contains("202"), refusal.getMessage());
        }
    }
}
