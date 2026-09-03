package com.numeraire.iso20022;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.iso20022.schema.Schema;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CatalogueMessagesTest {

    private static final Instant NOW = Instant.parse("2026-04-15T10:00:00Z");

    private static Money eur(String amount) {
        return Money.of(amount, Currencies.EUR);
    }

    private static Pacs008 payment() {
        return Pacs008.builder()
                .messageId("MSG-900").createdAt(NOW)
                .endToEndId("E2E-900")
                .amount(eur("5000.00"))
                .settlementDate(LocalDate.of(2026, 4, 15))
                .creditor("ANNA SCHMIDT", "DE89370400440532013000", "COBADEFF")
                .build();
    }

    @Nested
    @DisplayName("camt.056, a request and not a command")
    class CancellationRequests {

        @Test
        @DisplayName("it carries no outcome, because success is not this message's to declare")
        void aRequestHasNoResult() {
            Camt056 request = Camt056.builder()
                    .messageId("CANC-1").createdAt(NOW).caseId("CASE-1")
                    .cancelling(payment())
                    .because(Camt056.CancellationReason.DUPLICATE, "enviado duas vezes")
                    .build();

            assertEquals("CASE-1", request.caseId());
            assertEquals("E2E-900", request.originalEndToEndId());
            // There is no field here that can say "cancelled". The answer is a separate message.
            assertTrue(request.toString().contains("asking to cancel"));
        }

        @Test
        @DisplayName("the reason decides whether the beneficiary has to agree")
        void reasonDecidesConsent() {
            // A duplicate is money the beneficiary was never owed, and the receiving bank may
            // generally recover it. A change of mind carries no such power at all.
            Camt056 duplicate = Camt056.builder().caseId("C1").createdAt(NOW)
                    .cancelling(payment())
                    .because(Camt056.CancellationReason.DUPLICATE, null).build();
            assertFalse(duplicate.needsBeneficiaryConsent());

            Camt056 changedMind = Camt056.builder().caseId("C2").createdAt(NOW)
                    .cancelling(payment())
                    .because(Camt056.CancellationReason.CUSTOMER, null).build();
            assertTrue(changedMind.needsBeneficiaryConsent());
        }

        @Test
        @DisplayName("fraud does not grant a faster route, it grants a different one")
        void fraudNeedsConsentToo() {
            // Tempting to treat fraud as the strongest possible authority. It is not: it opens a
            // process that can freeze funds, which is slower and involves other people.
            assertFalse(Camt056.CancellationReason.FRAUD.recoverableWithoutConsent());
            assertTrue(Camt056.CancellationReason.TECHNICAL.recoverableWithoutConsent());
        }

        @Test
        @DisplayName("a cancellation without a case identifier is an orphan")
        void caseIdIsRequired() {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> Camt056.builder().caseId("  ").createdAt(NOW)
                            .cancelling(payment())
                            .because(Camt056.CancellationReason.DUPLICATE, null)
                            .build());
            assertTrue(error.getMessage().contains("what the camt.029 answers"), error.getMessage());
        }

        @Test
        @DisplayName("round-trips through its own XML")
        void roundTrip() {
            Camt056 request = Camt056.builder()
                    .messageId("CANC-2").createdAt(NOW).caseId("CASE-2")
                    .cancelling(payment())
                    .because(Camt056.CancellationReason.WRONG_CURRENCY, "moeda errada")
                    .build();

            Camt056 parsed = Camt056.parse(request.render());
            assertEquals(request.caseId(), parsed.caseId());
            assertEquals(request.reason(), parsed.reason());
            assertEquals(request.originalEndToEndId(), parsed.originalEndToEndId());
            assertEquals(request.originalAmount(), parsed.originalAmount());
            assertEquals("moeda errada", parsed.additionalInformation());
        }

        @Test
        @DisplayName("it satisfies its own schema")
        void schema() {
            Camt056 request = Camt056.builder()
                    .messageId("CANC-3").createdAt(NOW).caseId("CASE-3")
                    .cancelling(payment())
                    .because(Camt056.CancellationReason.FRAUD, null)
                    .build();

            Schema schema = Schema.Registry.forMessage("camt.056");
            assertTrue(schema.isValid(request.toXml()), schema.validate(request.toXml()).toString());
        }
    }

    @Nested
    @DisplayName("camt.029, the answer that may be no")
    class Resolutions {

        private Camt056 request() {
            return Camt056.builder()
                    .messageId("CANC-9").createdAt(NOW).caseId("CASE-9")
                    .cancelling(payment())
                    .because(Camt056.CancellationReason.CUSTOMER, null)
                    .build();
        }

        @Test
        @DisplayName("a refusal is a normal outcome and it closes the case")
        void refusalIsAnEnding() {
            // The path implementations forget. Handling only acceptance leaves the case open
            // forever and the payer told "in progress" indefinitely.
            Camt029 refused = request().refuse("RESO-1", NOW,
                    Camt029.RejectionReason.BENEFICIARY_REFUSED);

            assertEquals(Camt029.CancellationStatus.REJECTED, refused.status());
            assertTrue(refused.closesTheCase());
            assertFalse(refused.expectsReturn());
            assertTrue(refused.payerMessage().contains("recusou"), refused.payerMessage());
        }

        @Test
        @DisplayName("three of the five statuses do not end anything")
        void pendingIsNotAnEnding() {
            assertFalse(Camt029.CancellationStatus.PENDING.isTerminal());
            assertFalse(Camt029.CancellationStatus.ACCEPTED_PENDING_VALUE.isTerminal());
            assertTrue(Camt029.CancellationStatus.CANCELLED.isTerminal());
            assertTrue(Camt029.CancellationStatus.REJECTED.isTerminal());
            assertTrue(Camt029.CancellationStatus.PARTIALLY_CANCELLED.isTerminal());
        }

        @Test
        @DisplayName("an accepted cancellation is a promise, not a credit")
        void acceptanceIsNotMoney() {
            // CNCL says the funds will be sent back. They arrive as a pacs.004 with its own
            // settlement date, possibly days later and possibly for less after charges. Posting a
            // credit here books money that has not moved.
            Camt029 accepted = request().accept("RESO-2", NOW);

            assertEquals(Camt029.CancellationStatus.CANCELLED, accepted.status());
            assertTrue(accepted.expectsReturn(), "a pacs.004 should follow");
            assertTrue(accepted.closesTheCase());
        }

        @Test
        @DisplayName("a refusal without a reason cannot be explained to the payer")
        void refusalNeedsAReason() {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> Camt029.builder().caseId("C").createdAt(NOW)
                            .status(Camt029.CancellationStatus.REJECTED)
                            .build());
            assertTrue(error.getMessage().contains("more useful than that it did not work"),
                    error.getMessage());
        }

        @Test
        @DisplayName("a rejection reason on an acceptance contradicts itself")
        void reasonOnlyBelongsOnARefusal() {
            assertThrows(IllegalArgumentException.class,
                    () -> new Camt029("M", NOW, "C", null, null,
                            Camt029.CancellationStatus.CANCELLED,
                            Camt029.RejectionReason.LEGAL, null));
        }

        @Test
        @DisplayName("the case identifier is what ties the answer to the request")
        void matchingIsByCase() {
            Camt056 request = request();
            Camt029 answer = request.refuse("RESO-3", NOW, Camt029.RejectionReason.ALREADY_RETURNED);

            assertTrue(answer.answers(request));

            Camt056 different = Camt056.builder().caseId("OTHER").createdAt(NOW)
                    .cancelling(payment())
                    .because(Camt056.CancellationReason.DUPLICATE, null).build();
            assertFalse(answer.answers(different));
        }

        @Test
        @DisplayName("round-trips, refusal reason included")
        void roundTrip() {
            Camt029 refused = request().refuse("RESO-4", NOW,
                    Camt029.RejectionReason.INSUFFICIENT_FUNDS);

            Camt029 parsed = Camt029.parse(refused.render());
            assertEquals("CASE-9", parsed.caseId());
            assertEquals(Camt029.CancellationStatus.REJECTED, parsed.status());
            assertEquals(Camt029.RejectionReason.INSUFFICIENT_FUNDS, parsed.rejectionReason());
        }

        @Test
        @DisplayName("the whole exchange satisfies both schemas")
        void schemas() {
            Camt056 request = request();
            Camt029 answer = request.accept("RESO-5", NOW);

            assertTrue(Schema.Registry.forMessage("camt.056").isValid(request.toXml()),
                    Schema.Registry.forMessage("camt.056").validate(request.toXml()).toString());
            assertTrue(Schema.Registry.forMessage("camt.029").isValid(answer.toXml()),
                    Schema.Registry.forMessage("camt.029").validate(answer.toXml()).toString());
        }
    }

    @Nested
    @DisplayName("pain.001, an instruction and not a settlement")
    class Initiations {

        private Pain001 file() {
            return Pain001.builder()
                    .messageId("PAIN-1").createdAt(NOW)
                    .initiatingParty("INDUSTRIA EXEMPLO LTDA")
                    .requestedExecutionDate(LocalDate.of(2026, 5, 1))
                    .debtor("INDUSTRIA EXEMPLO LTDA", "DE89370400440532013000", "COBADEFF")
                    .pay("E2E-1", eur("1000.00"), "FORNECEDOR A", "FR1420041010050500013M02606", "BNPAFRPP", "NF 001")
                    .pay("E2E-2", eur("2500.50"), "FORNECEDOR B", "FR1420041010050500013M02606", "BNPAFRPP", "NF 002")
                    .build();
        }

        @Test
        @DisplayName("the control sum is computed, never accepted")
        void controlSumIsDerived() {
            // A control sum a caller can set is one that can disagree with the file it describes,
            // which is the exact corruption it exists to detect.
            Pain001 file = file();

            assertEquals(2, file.numberOfTransactions());
            assertEquals(eur("3500.50"), file.controlSum());
        }

        @Test
        @DisplayName("a file whose header disagrees with its contents is refused on parse")
        void headerMustMatchTheBody() {
            String tampered = file().render().replace(
                    "<CtrlSum>3500.50</CtrlSum>", "<CtrlSum>3500.00</CtrlSum>");

            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> Pain001.parse(tampered));
            assertTrue(error.getMessage().contains("an amount was altered"), error.getMessage());
        }

        @Test
        @DisplayName("a missing transaction is caught by the count")
        void countMustMatch() {
            String tampered = file().render().replace(
                    "<NbOfTxs>2</NbOfTxs>", "<NbOfTxs>3</NbOfTxs>");

            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> Pain001.parse(tampered));
            assertTrue(error.getMessage().contains("the file is incomplete"), error.getMessage());
        }

        @Test
        @DisplayName("the execution date is a request and can be weeks ahead")
        void theDateIsARequest() {
            // Unlike a pacs.008's settlement date, which is when money actually moves. A
            // future-dated file can still be cancelled and must not be reported as paid.
            Pain001 file = file();

            assertTrue(file.isFutureDated(LocalDate.of(2026, 4, 15)));
            assertFalse(file.isFutureDated(LocalDate.of(2026, 5, 1)));
        }

        @Test
        @DisplayName("two instructions cannot share an end-to-end identifier")
        void identifiersAreUnique() {
            // The status report would be ambiguous about which payment it refers to.
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> Pain001.builder().createdAt(NOW)
                            .requestedExecutionDate(LocalDate.of(2026, 5, 1))
                            .debtor("X", null, null)
                            .pay("SAME", eur("1.00"), "A", null, null, null)
                            .pay("SAME", eur("2.00"), "B", null, null, null)
                            .build());
            assertTrue(error.getMessage().contains("ambiguous"), error.getMessage());
        }

        @Test
        @DisplayName("one payment block debits one account and so carries one currency")
        void oneCurrencyPerBlock() {
            assertThrows(IllegalArgumentException.class,
                    () -> Pain001.builder().createdAt(NOW)
                            .requestedExecutionDate(LocalDate.of(2026, 5, 1))
                            .debtor("X", null, null)
                            .pay("A", eur("1.00"), "A", null, null, null)
                            .pay("B", Money.of("2.00", Currencies.USD), "B", null, null, null)
                            .build());
        }

        @Test
        @DisplayName("a file with no instructions pays nobody")
        void emptyIsRefused() {
            assertThrows(IllegalArgumentException.class,
                    () -> Pain001.builder().createdAt(NOW)
                            .requestedExecutionDate(LocalDate.of(2026, 5, 1))
                            .debtor("X", null, null)
                            .build());
        }

        @Test
        @DisplayName("batch booking is carried, because it changes the customer's statement")
        void batchBookingSurvives() {
            Pain001 perTransaction = Pain001.builder().createdAt(NOW)
                    .requestedExecutionDate(LocalDate.of(2026, 5, 1))
                    .debtor("X", null, null)
                    .batchBooking(false)
                    .pay("A", eur("1.00"), "A", null, null, null)
                    .build();

            assertFalse(Pain001.parse(perTransaction.render()).batchBooking());
            assertTrue(Pain001.parse(file().render()).batchBooking());
        }

        @Test
        @DisplayName("round-trips through its own XML and satisfies its schema")
        void roundTripAndSchema() {
            Pain001 file = file();
            Pain001 parsed = Pain001.parse(file.render());

            assertEquals(file.controlSum(), parsed.controlSum());
            assertEquals(file.numberOfTransactions(), parsed.numberOfTransactions());
            assertEquals(file.requestedExecutionDate(), parsed.requestedExecutionDate());
            assertEquals("NF 001", parsed.instructions().get(0).remittanceInformation());

            Schema schema = Schema.Registry.forMessage("pain.001");
            assertTrue(schema.isValid(file.toXml()), schema.validate(file.toXml()).toString());
        }

        @Test
        @DisplayName("it is an instruction, and the message type says so")
        void itIsNotASettlement() {
            // The pain/pacs boundary: routing on shape rather than on business area settles an
            // instruction nobody authorised.
            assertFalse(MessageType.parse("pain.001.001.09").isInterbankSettlement());
            assertTrue(MessageType.parse("pacs.008.001.08").isInterbankSettlement());
        }
    }

    @Nested
    @DisplayName("camt.052, provisional by definition")
    class IntradayReports {

        private Camt052 report() {
            return Camt052.builder()
                    .messageId("RPT-M1").createdAt(NOW).reportId("RPT-1")
                    .account("DE89370400440532013000", Currencies.EUR)
                    .asOf(NOW, LocalDate.of(2026, 4, 15))
                    .opening(eur("10000.00"))
                    .booked("B1", eur("2000.00"), true, LocalDate.of(2026, 4, 15), "NTRF")
                    .booked("B2", eur("500.00"), false, LocalDate.of(2026, 4, 15), "NTRF")
                    .pending("P1", eur("7500.00"), true, LocalDate.of(2026, 4, 15), "NTRF")
                    .build();
        }

        @Test
        @DisplayName("booked and pending are never added into one figure")
        void twoBalances() {
            // The whole point. Anything consequential uses the booked balance.
            Camt052 report = report();

            assertEquals(eur("11500.00"), report.bookedBalance());
            assertEquals(eur("19000.00"), report.expectedBalance());
            assertEquals(eur("7500.00"), report.pendingAmount());
        }

        @Test
        @DisplayName("it is never final, and says so in code rather than in a comment")
        void neverFinal() {
            assertFalse(report().isFinal());
            assertFalse(report().allEntriesAreBooked());

            Camt052 allBooked = Camt052.builder().createdAt(NOW)
                    .account("DE89370400440532013000", Currencies.EUR)
                    .opening(eur("100.00"))
                    .booked("B1", eur("50.00"), true, LocalDate.of(2026, 4, 15), "NTRF")
                    .build();
            assertTrue(allBooked.allEntriesAreBooked());
            // Still not final: more entries can arrive before the day closes.
            assertFalse(allBooked.isFinal());
        }

        @Test
        @DisplayName("direction is the credit flag, not the sign of the amount")
        void directionIsNotTheSign() {
            // Two statements of direction that can disagree is one too many.
            assertThrows(IllegalArgumentException.class,
                    () -> new Camt052.Entry("X", eur("-1.00"), true,
                            Camt052.Entry.Status.BOOKED, null, null, null));

            Camt052 report = report();
            assertEquals(eur("-500.00"), report.entries().get(1).signedAmount());
        }

        @Test
        @DisplayName("the entries and the balance are in the report's own currency")
        void oneCurrency() {
            assertThrows(IllegalArgumentException.class,
                    () -> Camt052.builder().createdAt(NOW)
                            .account("DE89370400440532013000", Currencies.EUR)
                            .opening(Money.of("100.00", Currencies.USD))
                            .booked("B1", eur("1.00"), true, null, null)
                            .build());
        }

        @Test
        @DisplayName("booked and pending entries are separable")
        void separable() {
            Camt052 report = report();
            assertEquals(2, report.bookedEntries().size());
            assertEquals(1, report.pendingEntries().size());
            assertTrue(Camt052.Entry.Status.BOOKED.isCertain());
            assertFalse(Camt052.Entry.Status.PENDING.isCertain());
        }

        @Test
        @DisplayName("it satisfies its own schema")
        void schema() {
            Camt052 report = report();
            Schema schema = Schema.Registry.forMessage("camt.052");
            assertTrue(schema.isValid(report.toXml()), schema.validate(report.toXml()).toString());
        }
    }

    @Test
    @DisplayName("every new message is in the catalogue and has a schema")
    void selfConsistency() {
        // What the platform emits is described by its own table and checkable against its own
        // constraints.
        for (String family : new String[] {"camt.056", "camt.029", "pain.001", "camt.052"}) {
            MessageType type = MessageType.parse(family + ".001.08");
            assertTrue(type.messageName().isPresent(), family);
            assertTrue(Schema.Registry.known().contains(family), family);
        }
    }
}
