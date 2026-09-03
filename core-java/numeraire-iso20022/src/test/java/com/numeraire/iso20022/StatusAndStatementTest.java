package com.numeraire.iso20022;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class StatusAndStatementTest {

    private static final Instant NOW = Instant.parse("2026-03-10T14:32:00Z");

    private static Money eur(String amount) {
        return Money.of(amount, Currencies.EUR);
    }

    private static Pacs008 payment() {
        return Pacs008.builder()
                .messageId("MSG001")
                .createdAt(NOW)
                .endToEndId("E2E-0001")
                .amount(eur("1000.00"))
                .settlementDate(LocalDate.of(2026, 3, 10))
                .creditor("HANS MUELLER", "DE89370400440532013000", "COBADEFF")
                .build();
    }

    @Nested
    class StatusReports {

        @Test
        @DisplayName("technically accepted is not paid, and the two are distinguishable")
        void actcIsNotSettlement() {
            // The classic error. ACTC means the receiving system could read the file; a payment can
            // be ACTC and rejected minutes later, and a sender that stops at the first report marks
            // it paid and never learns otherwise.
            Pacs002 report = Pacs002.replyingTo(payment())
                    .messageId("STS001").createdAt(NOW)
                    .technicallyAccepted("E2E-0001")
                    .build();

            Pacs002.TransactionStatus status = report.statusOf("E2E-0001").orElseThrow();
            assertTrue(status.isTechnicallyAccepted());
            assertFalse(status.isSettled(), "ACTC says nothing about whether money moved");
            assertFalse(status.isFinal(), "and the outcome is not decided");
            assertEquals(1, report.undecided().size());
            assertFalse(report.allSettled());
        }

        @Test
        @DisplayName("settlement completed is the only status that means the money moved")
        void acscIsSettlement() {
            Pacs002 report = Pacs002.replyingTo(payment())
                    .messageId("STS002").createdAt(NOW)
                    .settled("E2E-0001")
                    .build();

            assertTrue(report.statusOf("E2E-0001").orElseThrow().isSettled());
            assertTrue(report.statusOf("E2E-0001").orElseThrow().isFinal());
            assertTrue(report.allSettled());
            assertTrue(report.undecided().isEmpty());
        }

        @Test
        @DisplayName("one report carries a status per payment, not one for the group")
        void statusesArePerPayment() {
            // A file of a thousand comes back with nine hundred and ninety accepted and ten
            // rejected, in one message. Applying a group status to all of them loses the ten.
            Pacs002 report = Pacs002.builder()
                    .messageId("STS003").createdAt(NOW)
                    .originalMessage("MSG001", "pacs.008.001.08")
                    .settled("E2E-0001")
                    .settled("E2E-0002")
                    .rejected("E2E-0003", ReasonCode.AC04, "conta encerrada")
                    .rejected("E2E-0004", ReasonCode.AM04, "sem saldo")
                    .build();

            assertEquals(4, report.statuses().size());
            assertEquals(2, report.settled().size());
            assertEquals(2, report.rejected().size());
            assertFalse(report.allSettled());
        }

        @Test
        @DisplayName("the reason code says whether retrying could ever work")
        void reasonCodesDivideByWhatCanBeDone() {
            // AC04 is a closed account and will never succeed; AM04 is insufficient funds and might
            // succeed tomorrow. Treating them alike retries the impossible and abandons the unlucky.
            Pacs002 report = Pacs002.builder()
                    .messageId("STS004").createdAt(NOW)
                    .originalMessage("MSG001", "pacs.008.001.08")
                    .rejected("E2E-CLOSED", ReasonCode.AC04, null)
                    .rejected("E2E-BROKE", ReasonCode.AM04, null)
                    .build();

            assertEquals(ReasonCode.Disposition.PERMANENT,
                    report.statusOf("E2E-CLOSED").orElseThrow().disposition());
            assertEquals(ReasonCode.Disposition.TRANSIENT,
                    report.statusOf("E2E-BROKE").orElseThrow().disposition());

            assertTrue(ReasonCode.AM04.isWorthRetrying());
            assertFalse(ReasonCode.AC04.isWorthRetrying());
            assertTrue(ReasonCode.AC04.needsIntervention());
        }

        @Test
        @DisplayName("an unrecognised reason code is never read as success")
        void unknownCodesAreNotSuccess() {
            // The external code list is extended by the registration authority and by schemes.
            // Defaulting an unfamiliar code to accepted reports money as delivered that was not.
            assertEquals(ReasonCode.Disposition.UNKNOWN, ReasonCode.dispositionOf("ZZ99"));
            assertEquals(ReasonCode.Disposition.UNKNOWN, ReasonCode.dispositionOf(null));
            assertTrue(ReasonCode.find("ZZ99").isEmpty());
        }

        @Test
        @DisplayName("it round-trips through XML")
        void roundTrips() {
            Pacs002 original = Pacs002.builder()
                    .messageId("STS005").createdAt(NOW)
                    .originalMessage("MSG001", "pacs.008.001.08")
                    .settled("E2E-0001")
                    .rejected("E2E-0002", ReasonCode.AC01, "numero de conta invalido")
                    .pending("E2E-0003", "aguardando analise")
                    .build();

            Pacs002 parsed = Pacs002.parse(original.render());
            assertEquals(original.messageId(), parsed.messageId());
            assertEquals("MSG001", parsed.originalMessageId());
            assertEquals(3, parsed.statuses().size());
            assertTrue(parsed.statusOf("E2E-0001").orElseThrow().isSettled());
            assertEquals("AC01", parsed.statusOf("E2E-0002").orElseThrow().reasonCode());
            assertEquals("numero de conta invalido",
                    parsed.statusOf("E2E-0002").orElseThrow().additionalInformation());
            assertTrue(parsed.statusOf("E2E-0003").orElseThrow().isPending());
        }

        @Test
        @DisplayName("a report with no statuses reports nothing and is refused")
        void refusesAnEmptyReport() {
            assertThrows(IllegalArgumentException.class,
                    () -> Pacs002.builder().messageId("X").createdAt(NOW).build());
        }
    }

    @Nested
    class Returns {

        @Test
        @DisplayName("a return is a new payment, not a cancellation of the original")
        void aReturnIsItsOwnTransaction() {
            // Treating a return as a reversal leaves both sides of the first payment undone and the
            // returned funds unaccounted for, so the books are out by twice the amount.
            Pacs004 returned = Pacs004.builder()
                    .messageId("RTN001").createdAt(NOW)
                    .returnId("RTN-0001")
                    .returning(payment())
                    .settlementDate(LocalDate.of(2026, 3, 12))
                    .because(ReasonCode.AC04, "conta encerrada")
                    .build();

            assertEquals("RTN-0001", returned.returnId());
            assertEquals("E2E-0001", returned.originalEndToEndId());
            assertEquals(LocalDate.of(2026, 3, 12), returned.settlementDate(),
                    "its own settlement date, not the original's");
            assertEquals(ReasonCode.AC04, returned.reason().orElseThrow());
        }

        @Test
        @DisplayName("the returned amount can be less than the original, and usually is")
        void chargesAreNotGivenBack() {
            // Charges taken along the way are not returned. Code that asserts the two are equal
            // rejects an ordinary return; code that assumes they are equal posts the wrong figure.
            Pacs004 partial = Pacs004.builder()
                    .messageId("RTN002").createdAt(NOW)
                    .returnId("RTN-0002")
                    .returning(payment())
                    .returnedAmount(eur("980.00"))
                    .settlementDate(LocalDate.of(2026, 3, 12))
                    .because(ReasonCode.AC04, null)
                    .build();

            assertEquals(eur("980.00"), partial.returnedAmount());
            assertEquals(eur("20.00"), partial.chargesDeducted());
            assertFalse(partial.isFullReturn());
        }

        @Test
        @DisplayName("a return larger than the original is refused")
        void refusesAnInflatedReturn() {
            // More than arrived is never a return. It is a mistake or an attack, and either way the
            // receiving ledger must not post it.
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> Pacs004.builder()
                            .messageId("RTN003").createdAt(NOW)
                            .returnId("RTN-0003")
                            .returning(payment())
                            .returnedAmount(eur("1500.00"))
                            .settlementDate(LocalDate.of(2026, 3, 12))
                            .build());
            assertTrue(refusal.getMessage().contains("cannot send back more"), refusal.getMessage());
        }

        @Test
        @DisplayName("it round-trips through XML")
        void roundTrips() {
            Pacs004 original = Pacs004.builder()
                    .messageId("RTN004").createdAt(NOW)
                    .returnId("RTN-0004")
                    .returning(payment())
                    .returnedAmount(eur("975.50"))
                    .settlementDate(LocalDate.of(2026, 3, 12))
                    .because(ReasonCode.AC06, "conta bloqueada")
                    .build();

            Pacs004 parsed = Pacs004.parse(original.render());
            assertEquals("RTN-0004", parsed.returnId());
            assertEquals("E2E-0001", parsed.originalEndToEndId());
            assertEquals(eur("975.50"), parsed.returnedAmount());
            assertEquals(eur("1000.00"), parsed.originalAmount());
            assertEquals(eur("24.50"), parsed.chargesDeducted());
            assertEquals(ReasonCode.AC06, parsed.reason().orElseThrow());
        }

        @Test
        @DisplayName("an amount without its currency attribute is refused")
        void requiresTheCurrency() {
            String xml = Pacs004.builder()
                    .messageId("RTN005").createdAt(NOW).returnId("RTN-0005")
                    .returning(payment())
                    .settlementDate(LocalDate.of(2026, 3, 12))
                    .build().render();

            String stripped = xml.replace("<RtrdIntrBkSttlmAmt Ccy=\"EUR\">",
                    "<RtrdIntrBkSttlmAmt>");
            IllegalArgumentException refusal =
                    assertThrows(IllegalArgumentException.class, () -> Pacs004.parse(stripped));
            assertTrue(refusal.getMessage().contains("not money"), refusal.getMessage());
        }
    }

    @Nested
    class Statements {

        private Camt053 statement() {
            return Camt053.builder()
                    .messageId("CAMT001").createdAt(NOW)
                    .statementId("2026-069")
                    .account("DE89370400440532013000")
                    .opening(eur("50000.00"), LocalDate.of(2026, 3, 9))
                    .credit("REF-A", eur("12500.00"), LocalDate.of(2026, 3, 10),
                            LocalDate.of(2026, 3, 6), "NTRF", "PAGAMENTO CLIENTE")
                    .debit("REF-B", eur("3200.75"), LocalDate.of(2026, 3, 10),
                            LocalDate.of(2026, 3, 10), "NTRF", null)
                    .debit("REF-C", eur("15.00"), LocalDate.of(2026, 3, 10),
                            LocalDate.of(2026, 3, 10), "NCHG", "TARIFA")
                    .build();
        }

        @Test
        @DisplayName("the closing balance is derived from the entries")
        void closingIsDerived() {
            Camt053 statement = statement();

            assertEquals(eur("59284.25"), statement.closingBalance());
            assertEquals(eur("12500.00"), statement.totalCredits());
            assertEquals(eur("3215.75"), statement.totalDebits());
            assertEquals(
                    statement.openingBalance().plus(statement.totalCredits())
                            .minus(statement.totalDebits()),
                    statement.closingBalance());
        }

        @Test
        @DisplayName("the booking date and the value date are different things")
        void bookingAndValueDatesDiffer() {
            // A Friday transfer booked Monday has Friday's value date. Sorting by the wrong one
            // gives a running balance that does not match the bank's.
            Camt053 statement = statement();

            assertEquals(1, statement.backValued().size());
            Camt053.Entry backValued = statement.backValued().get(0);
            assertEquals("REF-A", backValued.reference());
            assertEquals(LocalDate.of(2026, 3, 10), backValued.bookingDate());
            assertEquals(LocalDate.of(2026, 3, 6), backValued.valueDate());
            assertTrue(backValued.isBackValued());
        }

        @Test
        @DisplayName("the direction is an indicator and the amount is always positive")
        void indicatorCarriesTheDirection() {
            Camt053 statement = statement();
            assertEquals("CRDT", statement.entries().get(0).creditDebitIndicator());
            assertEquals("DBIT", statement.entries().get(1).creditDebitIndicator());
            assertTrue(statement.entries().get(1).amount().isPositive());
            assertTrue(statement.entries().get(1).signedAmount().isNegative());

            assertThrows(IllegalArgumentException.class, () -> new Camt053.Entry(
                    "X", eur("-1.00"), false, LocalDate.of(2026, 3, 10),
                    LocalDate.of(2026, 3, 10), "NTRF", null));
        }

        @Test
        @DisplayName("it round-trips and verifies on the way back")
        void roundTrips() {
            Camt053 original = statement();
            Camt053 parsed = Camt053.parse(original.render());

            assertEquals(original.openingBalance(), parsed.openingBalance());
            assertEquals(original.closingBalance(), parsed.closingBalance());
            assertEquals(3, parsed.entries().size());
            assertEquals("DE89370400440532013000", parsed.accountIdentification());
            assertEquals("2026-069", parsed.statementId());
            assertEquals("NCHG", parsed.entries().get(2).bankTransactionCode());
            assertEquals("PAGAMENTO CLIENTE", parsed.entries().get(0).additionalInformation());
        }

        @Test
        @DisplayName("a statement that does not add up is rejected, as the MT940 is")
        void refusesAStatementThatDoesNotBalance() {
            String xml = statement().render();
            String tampered = xml.replace("59284.25", "99999.99");

            IllegalArgumentException refusal =
                    assertThrows(IllegalArgumentException.class, () -> Camt053.parse(tampered));
            assertTrue(refusal.getMessage().contains("does not add up"), refusal.getMessage());
        }

        @Test
        @DisplayName("a statement missing a typed balance is unusable and says so")
        void requiresBothBalances() {
            String xml = statement().render();
            String withoutClosing = xml.replaceFirst("(?s)<Bal>\\s*<Tp>\\s*<CdOrPrtry>\\s*"
                    + "<Cd>CLBD</Cd>.*?</Bal>", "");

            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> Camt053.parse(withoutClosing));
            assertTrue(refusal.getMessage().contains("CLBD"), refusal.getMessage());
        }

        @Test
        @DisplayName("an overdrawn balance is a debit indicator, not a minus sign")
        void handlesANegativeBalance() {
            Camt053 overdrawn = Camt053.builder()
                    .messageId("CAMT002").createdAt(NOW)
                    .account("DE89370400440532013000")
                    .opening(eur("1000.00"), LocalDate.of(2026, 3, 9))
                    .debit("REF", eur("2500.00"), LocalDate.of(2026, 3, 10),
                            LocalDate.of(2026, 3, 10), "NTRF", null)
                    .build();

            assertTrue(overdrawn.closingBalance().isNegative());
            assertTrue(overdrawn.render().contains("<CdtDbtInd>DBIT</CdtDbtInd>"));
            assertEquals(overdrawn.closingBalance(),
                    Camt053.parse(overdrawn.render()).closingBalance());
        }

        @Test
        @DisplayName("a statement with no entries opens and closes at the same figure")
        void handlesAnEmptyStatement() {
            Camt053 quiet = Camt053.builder()
                    .messageId("CAMT003").createdAt(NOW)
                    .account("DE89370400440532013000")
                    .opening(eur("50000.00"), LocalDate.of(2026, 3, 9))
                    .build();

            assertEquals(quiet.openingBalance(), quiet.closingBalance());
            assertEquals(quiet.closingBalance(), Camt053.parse(quiet.render()).closingBalance());
        }
    }
}
