package com.numeraire.iso20022;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.swift.Mt202;
import com.numeraire.swift.Mt940;
import com.numeraire.swift.Mt942;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TranslationTest {

    private static final Instant NOW = Instant.parse("2026-06-10T09:00:00Z");
    private static final LocalDate DATE = LocalDate.of(2026, 6, 10);
    private static final String SENDER = "COBADEFFXXX";
    private static final String RECEIVER = "BNPAFRPPXXX";

    private static Money eur(String amount) {
        return Money.of(amount, Currencies.EUR);
    }

    @Nested
    @DisplayName("pacs.009, the bank-to-bank leg")
    class InstitutionTransfers {

        @Test
        @DisplayName("a cover must name both underlying parties")
        void coverNeedsItsCustomers() {
            // The exact defect the COV variant was introduced to eliminate: correspondents moving
            // money for people they cannot see, so screening fails at every bank in the chain.
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> Pacs009.builder().createdAt(NOW).endToEndId("COV-1")
                            .amount(eur("1000000.00")).settlementDate(DATE)
                            .agents("COBADEFF", "BNPAFRPP")
                            .covering("PAGADOR SA", "   ", "E2E-1")
                            .build());

            assertTrue(error.getMessage().contains("cannot screen"), error.getMessage());
        }

        @Test
        @DisplayName("customer details on a non-cover transfer are a mislabelled cover")
        void theInverseIsAlsoRefused() {
            // Otherwise the correspondents treat it as the bank's own money and skip the screening
            // the details were put there for.
            assertThrows(IllegalArgumentException.class,
                    () -> new Pacs009("M", NOW, "E1", eur("100.00"), DATE, "COBADEFF", "BNPAFRPP",
                            null, false, "PAGADOR", "RECEBEDOR", null, null));
        }

        @Test
        @DisplayName("a cover exposes four names to screen and a plain transfer two")
        void namesToScreen() {
            Pacs009 plain = Pacs009.builder().createdAt(NOW).endToEndId("E1")
                    .amount(eur("500000.00")).settlementDate(DATE)
                    .agents("COBADEFF", "BNPAFRPP").build();
            assertEquals(2, plain.namesToScreen().size());

            Pacs009 cover = Pacs009.builder().createdAt(NOW).endToEndId("E2")
                    .amount(eur("500000.00")).settlementDate(DATE)
                    .agents("COBADEFF", "BNPAFRPP")
                    .covering("INDUSTRIA PAGADORA SA", "FORNECEDOR LTDA", "E2E-77")
                    .build();
            assertEquals(4, cover.namesToScreen().size());
            assertTrue(cover.namesToScreen().contains("INDUSTRIA PAGADORA SA"));
        }

        @Test
        @DisplayName("a cover knows which customer payment it funds")
        void pairing() {
            Pacs008 payment = Pacs008.builder()
                    .messageId("MSG-1").createdAt(NOW).endToEndId("E2E-77")
                    .amount(eur("500000.00")).settlementDate(DATE)
                    // covering(Pacs008) takes the underlying parties from the payment, so it needs
                    // a debtor as well as a creditor.
                    .debtor("INDUSTRIA PAGADORA SA", "DE89370400440532013000", "COBADEFF")
                    .creditor("FORNECEDOR LTDA", "FR1420041010050500013M02606", "BNPAFRPP")
                    .build();

            Pacs009 cover = Pacs009.builder().createdAt(NOW).endToEndId("COV-77")
                    .amount(eur("500000.00")).settlementDate(DATE)
                    .agents("COBADEFF", "BNPAFRPP")
                    .covering(payment)
                    .build();

            assertTrue(cover.covers(payment));
            assertTrue(cover.isCover());

            Pacs008 other = Pacs008.builder()
                    .messageId("MSG-2").createdAt(NOW).endToEndId("E2E-99")
                    .amount(eur("1.00")).settlementDate(DATE)
                    .creditor("OUTRO", null, null).build();
            assertFalse(cover.covers(other));
        }

        @Test
        @DisplayName("round-trips through its own XML, cover included")
        void roundTrip() {
            Pacs009 cover = Pacs009.builder()
                    .messageId("M-1").createdAt(NOW).endToEndId("COV-9")
                    .amount(eur("750000.00")).settlementDate(DATE)
                    .agents("COBADEFF", "BNPAFRPP")
                    .intermediary("CHASUS33")
                    .covering("PAGADOR SA", "BENEFICIARIO SA", "E2E-9")
                    .build();

            Pacs009 parsed = Pacs009.parse(cover.render());
            assertEquals(cover, parsed);
            assertTrue(parsed.isCover());
            assertEquals("CHASUS33", parsed.intermediary().orElseThrow());
        }
    }

    @Nested
    @DisplayName("pacs.009 to MT202 and back")
    class CoverTranslation {

        @Test
        @DisplayName("the bank leg translates without loss")
        void plainTransferIsLossless() {
            // Less in it than a customer payment: two BICs, an amount, a date. BICs do not truncate.
            Pacs009 transfer = Pacs009.builder().createdAt(NOW).endToEndId("TRF-001")
                    .amount(eur("2000000.00")).settlementDate(DATE)
                    .agents("COBADEFF", "BNPAFRPP").build();

            MtTranslator.Translation<Mt202> translated =
                    MtTranslator.toMt202(transfer, SENDER, RECEIVER);

            assertTrue(translated.isLossless(), translated.losses().toString());
            Mt202 mt = translated.requireLossless();
            assertEquals(eur("2000000.00"), mt.amount());
            assertEquals("BNPAFRPP", mt.beneficiaryInstitution());
            assertFalse(mt.isCoverPayment());
        }

        @Test
        @DisplayName("a truncated underlying name is reported, because screening fails silently")
        void truncationIsReported() {
            String longName = "COMPANHIA BRASILEIRA DE DISTRIBUICAO DE PRODUTOS ALIMENTICIOS E "
                    + "BEBIDAS DO NORDESTE SOCIEDADE ANONIMA DE CAPITAL ABERTO FILIAL RECIFE "
                    + "UNIDADE DE ARMAZENAGEM E LOGISTICA INTEGRADA NUMERO DOIS";
            assertTrue(longName.length() > 140, "the name is only " + longName.length());

            Pacs009 cover = Pacs009.builder().createdAt(NOW).endToEndId("COV-2")
                    .amount(eur("100000.00")).settlementDate(DATE)
                    .agents("COBADEFF", "BNPAFRPP")
                    .covering(longName, "BENEFICIARIO", "E2E-2")
                    .build();

            MtTranslator.Translation<Mt202> translated =
                    MtTranslator.toMt202(cover, SENDER, RECEIVER);

            assertFalse(translated.isLossless());
            assertTrue(translated.losses().stream()
                            .anyMatch(loss -> loss.contains("fails quietly rather than loudly")),
                    translated.losses().toString());
        }

        @Test
        @DisplayName("the link to the customer payment survives, in field 21")
        void theCoverKeepsItsLink() {
            // Field 21 is the only thing tying the funds to the instruction they cover, and it
            // does cross. What is lost is the structure of the names, not the link.
            Pacs009 cover = Pacs009.builder().createdAt(NOW).endToEndId("COV-3")
                    .amount(eur("100000.00")).settlementDate(DATE)
                    .agents("COBADEFF", "BNPAFRPP")
                    .covering("PAGADOR", "BENEFICIARIO", "E2E-3")
                    .build();

            MtTranslator.Translation<Mt202> out = MtTranslator.toMt202(cover, SENDER, RECEIVER);
            assertEquals("E2E-3", out.message().relatedReference());

            MtTranslator.Translation<Pacs009> back = MtTranslator.toPacs009(out.message());
            assertTrue(back.message().isCover());
            assertEquals("E2E-3", back.message().underlyingEndToEndId());
            assertTrue(back.losses().stream().anyMatch(loss -> loss.contains("free text")),
                    back.losses().toString());
        }

        @Test
        @DisplayName("a cover with nothing to put in field 21 is refused, not sent")
        void aCoverWithoutItsLinkIsRefused() {
            // Such a message arrives as money the receiving bank cannot match to anything, and it
            // sits in a suspense account until someone telephones.
            Pacs009 unlinked = Pacs009.builder().createdAt(NOW).endToEndId("COV-X")
                    .amount(eur("100000.00")).settlementDate(DATE)
                    .agents("COBADEFF", "BNPAFRPP")
                    .covering("PAGADOR", "BENEFICIARIO", null)
                    .build();

            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> MtTranslator.toMt202(unlinked, SENDER, RECEIVER));
            assertTrue(error.getMessage().contains("cannot match to anything"), error.getMessage());
        }

        @Test
        @DisplayName("what does survive survives exactly")
        void theAmountAndPartiesSurvive() {
            Pacs009 cover = Pacs009.builder().createdAt(NOW).endToEndId("COV-4")
                    .amount(eur("333333.33")).settlementDate(DATE)
                    .agents("COBADEFF", "BNPAFRPP")
                    .covering("PAGADOR SA", "BENEFICIARIO SA", "E2E-4")
                    .build();

            Pacs009 back = MtTranslator.toPacs009(
                    MtTranslator.toMt202(cover, SENDER, RECEIVER).message()).message();

            assertEquals(cover.settlementAmount(), back.settlementAmount());
            assertEquals(cover.settlementDate(), back.settlementDate());
            assertEquals(cover.creditorAgent(), back.creditorAgent());
            assertEquals(cover.underlyingDebtor(), back.underlyingDebtor());
            assertEquals(cover.underlyingCreditor(), back.underlyingCreditor());
            assertEquals(cover.underlyingEndToEndId(), back.underlyingEndToEndId());
        }
    }

    @Nested
    @DisplayName("camt.053 to MT940")
    class Statements {

        private Camt053 statement() {
            return Camt053.builder()
                    .messageId("MSG-S1").createdAt(NOW)
                    .account("DE89370400440532013000")
                    .opening(eur("100000.00"), LocalDate.of(2026, 6, 9))
                    .credit("REF-A", eur("25000.00"), DATE, DATE, "NTRF", "recebimento")
                    .debit("REF-B", eur("4000.00"), DATE, DATE, "NTRF", "pagamento")
                    .build();
        }

        @Test
        @DisplayName("the two messages must agree about the closing balance")
        void balancesMustAgree() {
            // The self-check worth having. If they disagree the translation dropped or duplicated
            // a movement, and a statement that does not add up is worse than none.
            MtTranslator.Translation<Mt940> translated =
                    MtTranslator.toMt940(statement(), SENDER, RECEIVER);

            assertEquals(statement().closingBalance(), translated.message().closingBalance());
            assertEquals(eur("121000.00"), translated.message().closingBalance());
        }

        @Test
        @DisplayName("every movement crosses")
        void everyLineCrosses() {
            Mt940 mt940 = MtTranslator.toMt940(statement(), SENDER, RECEIVER).message();

            assertEquals(2, mt940.lines().size());
            assertEquals(eur("25000.00"), mt940.totalCredits());
            assertEquals(eur("4000.00"), mt940.totalDebits());
        }

        @Test
        @DisplayName("a back-valued entry keeps its two dates apart")
        void backValuingSurvives() {
            // Built through line() rather than credit(), which would set the entry date equal to
            // the value date and erase the back-valuing the camt.053 went to the trouble of
            // stating.
            Camt053 backValued = Camt053.builder()
                    .messageId("MSG-S2").createdAt(NOW)
                    .account("DE89370400440532013000")
                    .opening(eur("1000.00"), LocalDate.of(2026, 6, 9))
                    .credit("REF-BV", eur("500.00"), DATE, LocalDate.of(2026, 6, 1), "NTRF", null)
                    .build();

            assertEquals(1, backValued.backValued().size());

            Mt940 mt940 = MtTranslator.toMt940(backValued, SENDER, RECEIVER).message();
            Mt940.StatementLine line = mt940.lines().get(0);
            assertEquals(LocalDate.of(2026, 6, 1), line.valueDate());
            assertEquals(DATE, line.entryDate());
        }

        @Test
        @DisplayName("a long reference is truncated and the loss is reported")
        void longReferences() {
            Camt053 statement = Camt053.builder()
                    .messageId("MSG-S3").createdAt(NOW)
                    .account("DE89370400440532013000")
                    .opening(eur("1000.00"), LocalDate.of(2026, 6, 9))
                    .credit("REFERENCIA-MUITO-LONGA-PARA-MT940", eur("100.00"), DATE, DATE,
                            "NTRF", null)
                    .build();

            MtTranslator.Translation<Mt940> translated =
                    MtTranslator.toMt940(statement, SENDER, RECEIVER);

            assertFalse(translated.isLossless());
            assertTrue(translated.losses().stream().anyMatch(loss -> loss.contains("holds 16")),
                    translated.losses().toString());
        }
    }

    @Nested
    @DisplayName("camt.052 to MT942")
    class IntradayReports {

        private Camt052 report() {
            return Camt052.builder()
                    .messageId("MSG-I1").createdAt(NOW).reportId("RPT-1")
                    .account("DE89370400440532013000", Currencies.EUR)
                    .asOf(NOW, DATE)
                    .opening(eur("50000.00"))
                    .booked("B1", eur("10000.00"), true, DATE, "NTRF")
                    .booked("SMALL", eur("50.00"), true, DATE, "NTRF")
                    .pending("P1", eur("30000.00"), true, DATE, "NTRF")
                    .build();
        }

        @Test
        @DisplayName("the pending distinction does not survive, and that is reported")
        void pendingIsLost() {
            // MT942 has no way to say "this may never happen", so every line arrives looking
            // equally real and a treasury system funds against money that has not arrived.
            MtTranslator.Translation<Mt942> translated =
                    MtTranslator.toMt942(report(), eur("100.00"), SENDER, RECEIVER);

            assertFalse(translated.isLossless());
            assertTrue(translated.losses().stream()
                            .anyMatch(loss -> loss.contains("has not arrived")),
                    translated.losses().toString());
        }

        @Test
        @DisplayName("what falls below the floor limit is omitted, and the omission is stated")
        void floorLimitOmits() {
            MtTranslator.Translation<Mt942> translated =
                    MtTranslator.toMt942(report(), eur("100.00"), SENDER, RECEIVER);

            // The 50.00 entry is below the floor and does not cross.
            assertEquals(2, translated.message().lines().size());
            assertTrue(translated.losses().stream()
                            .anyMatch(loss -> loss.contains("below the floor limit")),
                    translated.losses().toString());
        }

        @Test
        @DisplayName("neither message can close the day, which is what pairs them")
        void neitherIsFinal() {
            Camt052 report = report();
            Mt942 mt942 = MtTranslator.toMt942(report, eur("100.00"), SENDER, RECEIVER).message();

            assertFalse(report.isFinal());
            assertFalse(mt942.hasClosingBalance());
        }

        @Test
        @DisplayName("a report with nothing pending and nothing below the floor is lossless")
        void cleanTranslation() {
            Camt052 clean = Camt052.builder()
                    .messageId("MSG-I2").createdAt(NOW).reportId("RPT-2")
                    .account("DE89370400440532013000", Currencies.EUR)
                    .asOf(NOW, DATE)
                    .opening(eur("1000.00"))
                    .booked("B1", eur("500.00"), true, DATE, "NTRF")
                    .build();

            MtTranslator.Translation<Mt942> translated =
                    MtTranslator.toMt942(clean, eur("100.00"), SENDER, RECEIVER);

            assertTrue(translated.isLossless(), translated.losses().toString());
            assertEquals(1, translated.message().credits().count());
        }
    }

    @Test
    @DisplayName("every translation this platform performs is declared in the catalogue")
    void selfConsistency() {
        // What the translator implements matches what the message catalogue claims each message
        // replaces, so the two cannot drift apart.
        assertEquals("MT202", MessageType.parse("pacs.009.001.08").replacesMt().orElseThrow());
        assertEquals("MT940", MessageType.parse("camt.053.001.08").replacesMt().orElseThrow());
        assertEquals("MT942", MessageType.parse("camt.052.001.08").replacesMt().orElseThrow());
        assertEquals("MT103", MessageType.parse("pacs.008.001.08").replacesMt().orElseThrow());
    }
}
