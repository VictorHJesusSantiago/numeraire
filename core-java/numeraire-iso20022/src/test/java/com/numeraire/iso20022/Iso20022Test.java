package com.numeraire.iso20022;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.iso20022.xml.XmlElement;
import com.numeraire.iso20022.xml.XmlParser;
import com.numeraire.swift.Mt103;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Iso20022Test {

    private static Pacs008 sample() {
        return Pacs008.builder()
                .messageId("MSG20260310001")
                .createdAt(Instant.parse("2026-03-10T14:32:00Z"))
                .endToEndId("E2E-20260310-0001")
                .amount(Money.of("1234.56", Currencies.USD))
                .settlementDate(LocalDate.of(2026, 3, 10))
                .debtor("ANA RIBEIRO", "BR9700360305000010009795493P1", "ITAUBRSP")
                .creditor("HANS MUELLER", "DE89370400440532013000", "COBADEFF")
                .remittanceInformation("INVOICE 4471")
                .chargeBearer(Pacs008.ChargeBearer.DEBT)
                .build();
    }

    @Nested
    class TheXmlReader {

        @Test
        @DisplayName("a document type declaration is refused rather than skipped")
        void refusesDoctype() {
            // This is how an external entity reference arrives, and a payment system that reads a
            // file off the network must not be talked into resolving a URL it finds inside it.
            String attack = "<?xml version=\"1.0\"?>\n"
                    + "<!DOCTYPE Document [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>\n"
                    + "<Document><x>&x;</x></Document>";

            IllegalArgumentException refusal =
                    assertThrows(IllegalArgumentException.class, () -> XmlParser.parse(attack));
            assertTrue(refusal.getMessage().contains("document type declaration"),
                    refusal.getMessage());
        }

        @Test
        @DisplayName("an entity other than the five XML defines is refused")
        void refusesUnknownEntities() {
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> XmlParser.parse("<Document><Nm>&payload;</Nm></Document>"));
            assertTrue(refusal.getMessage().contains("not one of the five"), refusal.getMessage());
        }

        @Test
        @DisplayName("the five defined entities round-trip")
        void handlesTheDefinedEntities() {
            // The ampersand has to be escaped first, or the ampersand of &lt; becomes &amp;lt; and
            // a beneficiary called "Smith & Sons" comes out as literal markup.
            XmlElement element = XmlElement.of("Nm", "Smith & Sons <Ltd>");
            String rendered = element.render();

            assertTrue(rendered.contains("Smith &amp; Sons &lt;Ltd&gt;"), rendered);
            assertEquals("Smith & Sons <Ltd>", XmlParser.parse(rendered).text());
        }

        @Test
        @DisplayName("the namespace prefix is dropped so lookups do not have to guess it")
        void dropsPrefixes() {
            XmlElement parsed = XmlParser.parse(
                    "<ns:Document xmlns:ns=\"urn:x\"><ns:GrpHdr><ns:MsgId>M1</ns:MsgId>"
                            + "</ns:GrpHdr></ns:Document>", "urn:x");

            assertEquals("Document", parsed.name());
            assertEquals("M1", parsed.requireTextAt("GrpHdr", "MsgId"));
        }

        @Test
        @DisplayName("self-closing tags, comments and attributes all parse")
        void handlesTheRest() {
            XmlElement parsed = XmlParser.parse(
                    "<?xml version=\"1.0\"?><!-- a comment -->"
                            + "<Doc><Amt Ccy=\"USD\">10.00</Amt><Empty/></Doc>");

            assertEquals("10.00", parsed.requireTextAt("Amt"));
            assertEquals("USD", parsed.path("Amt").orElseThrow().attribute("Ccy").orElseThrow());
            assertTrue(parsed.child("Empty").isPresent());
        }

        @Test
        @DisplayName("duplicate attributes are refused instead of silently overwriting")
        void refusesDuplicateAttributes() {
            assertThrows(IllegalArgumentException.class,
                    () -> XmlParser.parse("<Doc><Amt Ccy=\"USD\" Ccy=\"BRL\">10</Amt></Doc>"));
        }

        @Test
        @DisplayName("undeclared namespace prefixes and excessive nesting are refused")
        void boundsStructure() {
            assertThrows(IllegalArgumentException.class,
                    () -> XmlParser.parse("<ns:Document><ns:Body/></ns:Document>"));
            assertThrows(IllegalArgumentException.class,
                    () -> XmlParser.parse(
                            "<ns:Doc xmlns:ns=\"urn:x\" xmlns:other=\"urn:x\"></other:Doc>",
                            "urn:x"));
            String nested = "<A>".repeat(129) + "x" + "</A>".repeat(129);
            assertThrows(IllegalArgumentException.class, () -> XmlParser.parse(nested));
        }

        @Test
        @DisplayName("a mismatched closing tag is reported")
        void detectsMismatchedTags() {
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> XmlParser.parse("<Doc><Nm>x</Nom></Doc>"));
            assertTrue(refusal.getMessage().contains("closed by"), refusal.getMessage());
        }

        @Test
        @DisplayName("a path that does not exist names itself in the message")
        void reportsMissingPaths() {
            XmlElement parsed = XmlParser.parse("<Doc><A><B>x</B></A></Doc>");
            assertEquals("x", parsed.requireTextAt("A", "B"));
            assertTrue(parsed.textAt("A", "C").isEmpty());

            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> parsed.requireTextAt("A", "C"));
            assertTrue(refusal.getMessage().contains("A/C"), refusal.getMessage());
        }
    }

    @Nested
    class ThePacs008 {

        @Test
        @DisplayName("it round-trips through XML")
        void roundTrips() {
            Pacs008 original = sample();
            Pacs008 parsed = Pacs008.parse(original.render());

            assertEquals(original.messageId(), parsed.messageId());
            assertEquals(original.endToEndId(), parsed.endToEndId());
            assertEquals(original.interbankSettlementAmount(), parsed.interbankSettlementAmount());
            assertEquals(original.settlementDate(), parsed.settlementDate());
            assertEquals(original.creditorName(), parsed.creditorName());
            assertEquals(original.creditorAccount(), parsed.creditorAccount());
            assertEquals(original.chargeBearer(), parsed.chargeBearer());
            assertEquals(original.remittanceInformation(), parsed.remittanceInformation());
        }

        @Test
        @DisplayName("a payment message with another namespace is refused")
        void refusesWrongNamespace() {
            String forged = sample().render().replace(Pacs008.NAMESPACE, "urn:attacker:payload");
            assertThrows(IllegalArgumentException.class, () -> Pacs008.parse(forged));
        }

        @Test
        @DisplayName("the decimal separator is a full stop, the opposite of the MT format")
        void usesAFullStop() {
            // A system handling both formats has two amount conventions that differ in one
            // character, and the wrong one produces an amount a hundred times out that still parses.
            String xml = sample().render();
            assertTrue(xml.contains(">1234.56<"), xml);
            assertFalse(xml.contains("1234,56"));
        }

        @Test
        @DisplayName("the currency is an attribute, and an amount without it is refused")
        void requiresTheCurrencyAttribute() {
            String xml = sample().render();
            assertTrue(xml.contains("Ccy=\"USD\""), xml);

            String withoutCurrency = xml.replace(" Ccy=\"USD\"", "");
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> Pacs008.parse(withoutCurrency));
            assertTrue(refusal.getMessage().contains("not money"), refusal.getMessage());
        }

        @Test
        @DisplayName("remittance information longer than 140 characters is refused when it is built")
        void enforcesTheRemittanceLimit() {
            assertThrows(IllegalArgumentException.class, () -> Pacs008.builder()
                    .messageId("M").endToEndId("E")
                    .amount(Money.of("1.00", Currencies.USD))
                    .settlementDate(LocalDate.of(2026, 3, 10))
                    .creditor("X", null, null)
                    .remittanceInformation("x".repeat(141))
                    .build());
        }

        @Test
        @DisplayName("the charge bearer decides whether the creditor gets the full amount")
        void chargeBearer() {
            assertTrue(sample().creditorReceivesFullAmount());

            Pacs008 shared = Pacs008.builder()
                    .messageId("M").endToEndId("E")
                    .amount(Money.of("1.00", Currencies.USD))
                    .settlementDate(LocalDate.of(2026, 3, 10))
                    .creditor("X", null, null)
                    .chargeBearer(Pacs008.ChargeBearer.SHAR)
                    .build();
            assertFalse(shared.creditorReceivesFullAmount());
        }

        @Test
        @DisplayName("a document that is not a pacs.008 says so")
        void refusesOtherMessages() {
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> Pacs008.parse("<Document><FIToFIPmtStsRpt/></Document>"));
            assertTrue(refusal.getMessage().contains("not a pacs.008"), refusal.getMessage());
        }
    }

    @Nested
    class Translation {

        @Test
        @DisplayName("MT to ISO carries the payment and cannot invent the structure")
        void mtToIso() {
            Mt103 mt = Mt103.builder()
                    .from("ITAUBRSP").to("DEUTDEFF")
                    .reference("REF20260310001")
                    .valueDate(LocalDate.of(2026, 3, 10))
                    .amount(Money.of("1234.56", Currencies.USD))
                    .orderingCustomer("/12345678901\nANA RIBEIRO\nSAO PAULO BR")
                    .beneficiary("/DE89370400440532013000\nHANS MUELLER\nFRANKFURT DE")
                    .remittanceInformation("INVOICE 4471")
                    .charges(Mt103.Charges.OUR)
                    .build();

            MtTranslator.Translation<Pacs008> result = MtTranslator.toPacs008(mt);
            Pacs008 pacs = result.message();

            assertEquals(Money.of("1234.56", Currencies.USD), pacs.interbankSettlementAmount());
            assertEquals("DE89370400440532013000", pacs.creditorAccount());
            assertEquals("HANS MUELLER FRANKFURT DE", pacs.creditorName());
            assertEquals(Pacs008.ChargeBearer.DEBT, pacs.chargeBearer());

            assertFalse(result.isLossless(), "free text cannot become structure");
            assertTrue(result.losses().stream().anyMatch(loss -> loss.contains("free text")));
        }

        @Test
        @DisplayName("a long creditor name does not fit MT field 59, and the loss is reported")
        void isoToMtTruncatesLongNames() {
            // 140 characters in ISO against four lines of 35 in MT, one of which is the account:
            // 105 usable. A long corporate name is truncated and the receiving bank may not be able
            // to identify who the payment is for.
            String longName = "SOCIEDADE BRASILEIRA DE PARTICIPACOES INDUSTRIAIS E "
                    + "COMERCIAIS DO NORDESTE SOCIEDADE ANONIMA DE CAPITAL ABERTO";
            assertTrue(longName.length() > 105);

            Pacs008 pacs = Pacs008.builder()
                    .messageId("M").endToEndId("SHORT")
                    .amount(Money.of("1000.00", Currencies.USD))
                    .settlementDate(LocalDate.of(2026, 3, 10))
                    .creditor(longName, "DE89370400440532013000", "COBADEFF")
                    .build();

            MtTranslator.Translation<Mt103> result =
                    MtTranslator.toMt103(pacs, "ITAUBRSP", "DEUTDEFF");

            assertFalse(result.isLossless());
            assertTrue(result.losses().stream().anyMatch(loss ->
                    loss.contains("identify the beneficiary")), result.losses().toString());
            assertThrows(IllegalStateException.class, result::requireLossless);
        }

        @Test
        @DisplayName("an end-to-end identifier longer than sixteen characters loses the reference")
        void isoToMtTruncatesTheReference() {
            // ISO holds 35 and MT field 20 holds 16. The two banks lose the reference they would
            // have used to talk about the payment.
            Pacs008 pacs = Pacs008.builder()
                    .messageId("M")
                    .endToEndId("E2E-20260310-000000000000001")
                    .amount(Money.of("1000.00", Currencies.USD))
                    .settlementDate(LocalDate.of(2026, 3, 10))
                    .creditor("HANS MUELLER", null, null)
                    .build();

            MtTranslator.Translation<Mt103> result =
                    MtTranslator.toMt103(pacs, "ITAUBRSP", "DEUTDEFF");

            assertEquals(16, result.message().reference().length());
            assertTrue(result.losses().stream().anyMatch(loss -> loss.contains("field 20")));
        }

        @Test
        @DisplayName("SLEV has no MT equivalent and the guess is reported as one")
        void slevHasNoEquivalent() {
            Pacs008 pacs = Pacs008.builder()
                    .messageId("M").endToEndId("SHORT")
                    .amount(Money.of("1000.00", Currencies.USD))
                    .settlementDate(LocalDate.of(2026, 3, 10))
                    .creditor("HANS MUELLER", null, null)
                    .chargeBearer(Pacs008.ChargeBearer.SLEV)
                    .build();

            MtTranslator.Translation<Mt103> result =
                    MtTranslator.toMt103(pacs, "ITAUBRSP", "DEUTDEFF");

            assertEquals(Mt103.Charges.SHA, result.message().charges());
            assertTrue(result.losses().stream().anyMatch(loss -> loss.contains("guess")),
                    result.losses().toString());
        }

        @Test
        @DisplayName("a payment that fits both formats translates losslessly")
        void shortPaymentsSurvive() {
            Pacs008 pacs = Pacs008.builder()
                    .messageId("M").endToEndId("REF001")
                    .amount(Money.of("1000.00", Currencies.USD))
                    .settlementDate(LocalDate.of(2026, 3, 10))
                    .debtor("ANA RIBEIRO", null, "ITAUBRSP")
                    .creditor("HANS MUELLER", "DE89370400440532013000", "COBADEFF")
                    .remittanceInformation("INVOICE 4471")
                    .chargeBearer(Pacs008.ChargeBearer.DEBT)
                    .build();

            MtTranslator.Translation<Mt103> result =
                    MtTranslator.toMt103(pacs, "ITAUBRSP", "DEUTDEFF");

            Mt103 mt = result.requireLossless();
            assertEquals(Money.of("1000.00", Currencies.USD), mt.amount());
            assertEquals(Mt103.Charges.OUR, mt.charges());
            assertTrue(mt.beneficiary().contains("DE89370400440532013000"));
            assertTrue(mt.beneficiary().contains("HANS MUELLER"));
        }

        @Test
        @DisplayName("the amount survives a round trip through both formats")
        void amountsSurviveBothWays() {
            // The two formats disagree on the decimal separator, so this is the check that the
            // conversion does not quietly move the point.
            Pacs008 pacs = sample();
            Mt103 mt = MtTranslator.toMt103(pacs, "ITAUBRSP", "DEUTDEFF").message();
            Pacs008 back = MtTranslator.toPacs008(mt).message();

            assertEquals(pacs.interbankSettlementAmount(), mt.amount());
            assertEquals(pacs.interbankSettlementAmount(), back.interbankSettlementAmount());
            assertEquals(pacs.settlementDate(), back.settlementDate());
        }
    }
}
