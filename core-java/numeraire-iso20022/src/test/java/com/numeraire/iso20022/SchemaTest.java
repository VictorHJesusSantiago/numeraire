package com.numeraire.iso20022;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.iso20022.schema.Schema;
import com.numeraire.iso20022.schema.Schemas;
import com.numeraire.iso20022.xml.XmlParser;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SchemaTest {

    private static final Instant NOW = Instant.parse("2026-03-10T14:32:00Z");

    private static Money eur(String amount) {
        return Money.of(amount, Currencies.EUR);
    }

    private static Pacs008 payment() {
        return Pacs008.builder()
                .messageId("MSG001").createdAt(NOW)
                .endToEndId("E2E-0001")
                .amount(eur("1000.00"))
                .settlementDate(LocalDate.of(2026, 3, 10))
                .creditor("HANS MUELLER", "DE89370400440532013000", "COBADEFF")
                .chargeBearer(Pacs008.ChargeBearer.DEBT)
                .build();
    }

    @Test
    @DisplayName("a well-formed message satisfies its schema")
    void validMessagePasses() {
        Schema schema = Schema.Registry.forMessage("pacs.008");
        assertTrue(schema.isValid(payment().toXml()), schema.validate(payment().toXml()).toString());
    }

    @Test
    @DisplayName("every violation is reported, not the first")
    void reportsEveryViolation() {
        // An operator fixing one and resubmitting into the next is two rejections and two days.
        String broken = "<Document><FIToFICstmrCdtTrf><GrpHdr>"
                + "<MsgId>" + "X".repeat(40) + "</MsgId>"
                + "</GrpHdr></FIToFICstmrCdtTrf></Document>";

        List<String> violations = Schema.Registry.forMessage("pacs.008")
                .validate(XmlParser.parse(broken));

        assertTrue(violations.size() > 3, violations.toString());
        assertTrue(violations.stream().anyMatch(v -> v.contains("MsgId holds 35")), violations.toString());
        assertTrue(violations.stream().anyMatch(v -> v.contains("CreDtTm")), violations.toString());
    }

    @Test
    @DisplayName("a reference one character too long is rejected, not truncated")
    void maxLength() {
        // Max35Text is thirty-five characters, and a thirty-six character reference is rejected by
        // the receiver rather than shortened by it.
        Pacs008 tooLong = Pacs008.builder()
                .messageId("MSG001").createdAt(NOW)
                .endToEndId("E".repeat(36))
                .amount(eur("1000.00"))
                .settlementDate(LocalDate.of(2026, 3, 10))
                .creditor("HANS MUELLER", null, null)
                .build();

        List<String> violations = Schema.Registry.forMessage("pacs.008").validate(tooLong.toXml());
        assertTrue(violations.stream().anyMatch(v -> v.contains("rather than truncating")),
                violations.toString());
    }

    @Test
    @DisplayName("an amount with no currency attribute violates the schema as well as the parser")
    void currencyAttribute() {
        String stripped = payment().render().replace(" Ccy=\"EUR\"", "");

        List<String> violations = Schema.Registry.forMessage("pacs.008")
                .validate(XmlParser.parse(stripped));
        assertTrue(violations.stream().anyMatch(v -> v.contains("Ccy attribute")),
                violations.toString());
    }

    @Test
    @DisplayName("a value outside the enumeration is a rejection, not an extension point")
    void enumeration() {
        String invented = payment().render().replace("<ChrgBr>DEBT</ChrgBr>",
                "<ChrgBr>MINE</ChrgBr>");

        List<String> violations = Schema.Registry.forMessage("pacs.008")
                .validate(XmlParser.parse(invented));
        assertTrue(violations.stream().anyMatch(v -> v.contains("not an extension point")),
                violations.toString());
    }

    @Test
    @DisplayName("a BIC-shaped string that is not a BIC is caught by the pattern")
    void patterns() {
        // An eight-character string that happens to be the right length is not a BIC.
        String wrong = payment().render().replace("COBADEFF", "12345678");

        List<String> violations = Schema.Registry.forMessage("pacs.008")
                .validate(XmlParser.parse(wrong));
        assertTrue(violations.stream().anyMatch(v -> v.contains("must be a BIC")),
                violations.toString());
    }

    @Test
    @DisplayName("a statement without both balances is not reconcilable and the schema says so")
    void statementCardinality() {
        Camt053 statement = Camt053.builder()
                .messageId("CAMT001").createdAt(NOW)
                .account("DE89370400440532013000")
                .opening(eur("50000.00"), LocalDate.of(2026, 3, 9))
                .credit("REF", eur("100.00"), LocalDate.of(2026, 3, 10),
                        LocalDate.of(2026, 3, 10), "NTRF", null)
                .build();

        assertTrue(Schema.Registry.forMessage("camt.053").isValid(statement.toXml()));

        String withoutClosing = statement.render()
                .replaceFirst("(?s)<Bal>\\s*<Tp>\\s*<CdOrPrtry>\\s*<Cd>CLBD</Cd>.*?</Bal>", "");
        List<String> violations = Schema.Registry.forMessage("camt.053")
                .validate(XmlParser.parse(withoutClosing));

        assertTrue(violations.stream().anyMatch(v -> v.contains("Bal occurs 1")),
                violations.toString());
    }

    @Test
    @DisplayName("a notification carrying balances violates its own schema")
    void notificationHasNoBalances() {
        // The constraint that says a camt.054 is not a statement: zero balances, not optional ones.
        Camt054 notification = Camt054.builder()
                .messageId("NTFN-001").createdAt(NOW)
                .account("DE89370400440532013000", Currencies.EUR)
                .credit("REF-A", eur("12500.00"), LocalDate.of(2026, 3, 10),
                        LocalDate.of(2026, 3, 10), "NTRF", null)
                .build();

        assertTrue(Schema.Registry.forMessage("camt.054").isValid(notification.toXml()));

        String withBalance = notification.render().replace("</Ntfctn>",
                "<Bal><Tp><CdOrPrtry><Cd>CLBD</Cd></CdOrPrtry></Tp></Bal></Ntfctn>");
        assertFalse(Schema.Registry.forMessage("camt.054")
                .isValid(XmlParser.parse(withBalance)));
    }

    @Test
    @DisplayName("require throws listing everything, for a caller that cannot proceed")
    void requireThrows() {
        Schema.SchemaViolation violation = assertThrows(Schema.SchemaViolation.class,
                () -> Schema.Registry.forMessage("pacs.008")
                        .require(XmlParser.parse("<Document></Document>")));

        assertTrue(violation.violations().size() > 1);
        assertTrue(violation.getMessage().startsWith("pacs.008.001.08:"), violation.getMessage());
    }

    @Test
    @DisplayName("every message this platform produces has a schema registered")
    void everyMessageIsCovered() {
        assertEquals(
                java.util.Set.of("pacs.008", "pacs.002", "pacs.004", "camt.053", "camt.054",
                        "camt.052", "camt.056", "camt.029", "pain.001"),
                Schema.Registry.known());
        // A message the platform does not produce has no schema, and asking for one says so rather
        // than returning something permissive.
        assertThrows(IllegalArgumentException.class,
                () -> Schema.Registry.forMessage("pacs.009"));
    }

    @Test
    @DisplayName("the schemas the platform produces validate their own output")
    void selfConsistency() {
        // The check that matters: what this codebase emits satisfies the constraints it states.
        Pacs002 status = Pacs002.builder()
                .messageId("STS001").createdAt(NOW)
                .originalMessage("MSG001", "pacs.008.001.08")
                .settled("E2E-0001")
                .build();
        assertTrue(Schema.Registry.forMessage("pacs.002").isValid(status.toXml()),
                Schema.Registry.forMessage("pacs.002").validate(status.toXml()).toString());

        Pacs004 returned = Pacs004.builder()
                .messageId("RTN001").createdAt(NOW).returnId("RTN-0001")
                .returning(payment())
                .settlementDate(LocalDate.of(2026, 3, 12))
                .because(ReasonCode.AC04, "conta encerrada")
                .build();
        assertTrue(Schema.Registry.forMessage("pacs.004").isValid(returned.toXml()),
                Schema.Registry.forMessage("pacs.004").validate(returned.toXml()).toString());
    }
}
