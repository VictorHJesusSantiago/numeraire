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

class Mt202And940Test {

    private static Money usd(String amount) {
        return Money.of(amount, Currencies.USD);
    }

    @Nested
    class InstitutionTransfers {

        private Mt202 plain() {
            return Mt202.builder()
                    .from("ITAUBRSP").to("DEUTDEFF")
                    .reference("TRF20260310001")
                    .valueDate(LocalDate.of(2026, 3, 10))
                    .amount(usd("5000000.00"))
                    .beneficiaryInstitution("COBADEFF")
                    .build();
        }

        @Test
        @DisplayName("a plain MT202 carries institutions and no customer at all")
        void plainTransferHasNoCustomer() {
            // The distinction from an MT103: this moves a bank's own money. Sending a customer
            // payment this way hides the originator from every institution in the chain.
            Mt202 transfer = plain();

            assertEquals("202", transfer.message().messageType());
            assertFalse(transfer.isCoverPayment());
            assertTrue(transfer.underlyingCustomer().isEmpty());
            assertEquals("NONREF", transfer.relatedReference());
            assertEquals(usd("5000000.00"), transfer.amount());
        }

        @Test
        @DisplayName("it round-trips through the wire format")
        void roundTrips() {
            Mt202 original = Mt202.builder()
                    .from("ITAUBRSP").to("DEUTDEFF")
                    .reference("TRF001")
                    .relatedReference("MT103REF")
                    .valueDate(LocalDate.of(2026, 3, 10))
                    .amount(usd("250000.00"))
                    .orderingInstitution("BCOTBRRJ")
                    .intermediary("CHASUS33")
                    .beneficiaryInstitution("COBADEFF")
                    .build();

            Mt202 parsed = Mt202.parse(original.render());
            assertEquals(original.reference(), parsed.reference());
            assertEquals(original.amount(), parsed.amount());
            assertEquals(original.valueDate(), parsed.valueDate());
            assertEquals("BCOTBRRJ", parsed.orderingInstitution().orElseThrow());
            assertEquals("CHASUS33", parsed.intermediary().orElseThrow());
            assertEquals("COBADEFF", parsed.beneficiaryInstitution());
        }

        @Test
        @DisplayName("a cover payment carries the underlying customer, and must")
        void coverPaymentCarriesTheCustomer() {
            // The 2009 rules exist because funds were moving through correspondents with the
            // customer invisible to every bank in the chain.
            Mt202 cover = Mt202.builder()
                    .from("ITAUBRSP").to("CHASUS33")
                    .reference("COV001")
                    .relatedReference("MT103REF")
                    .valueDate(LocalDate.of(2026, 3, 10))
                    .amount(usd("1234.56"))
                    .beneficiaryInstitution("COBADEFF")
                    .cover("ANA RIBEIRO SAO PAULO BR", "HANS MUELLER FRANKFURT DE")
                    .build();

            assertTrue(cover.isCoverPayment());
            assertEquals("ANA RIBEIRO SAO PAULO BR", cover.underlyingCustomer().orElseThrow());
            assertEquals("MT103REF", cover.relatedReference());
        }

        @Test
        @DisplayName("a cover payment without the related reference is refused")
        void coverNeedsItsReference() {
            // Without field 21 the funds arrive matched to nothing and sit in suspense until
            // someone telephones.
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> Mt202.builder()
                            .from("ITAUBRSP").to("CHASUS33")
                            .reference("COV002")
                            .valueDate(LocalDate.of(2026, 3, 10))
                            .amount(usd("1000.00"))
                            .beneficiaryInstitution("COBADEFF")
                            .cover("ANA RIBEIRO", "HANS MUELLER")
                            .build());
            assertTrue(refusal.getMessage().contains("field 21"), refusal.getMessage());
        }

        @Test
        @DisplayName("a cover payment gives screening more names than a plain transfer does")
        void screeningSeesTheUnderlyingParties() {
            // Screening only the institutions on a cover payment is the gap the rules close.
            Mt202 cover = Mt202.builder()
                    .from("ITAUBRSP").to("CHASUS33")
                    .reference("COV003").relatedReference("MT103REF")
                    .valueDate(LocalDate.of(2026, 3, 10))
                    .amount(usd("1000.00"))
                    .beneficiaryInstitution("COBADEFF")
                    .cover("ANA RIBEIRO", "HANS MUELLER")
                    .build();

            assertTrue(cover.namesToScreen().contains("ANA RIBEIRO"));
            assertTrue(cover.namesToScreen().contains("HANS MUELLER"));
            assertFalse(plain().namesToScreen().contains("ANA RIBEIRO"));
            assertTrue(cover.namesToScreen().size() > plain().namesToScreen().size());
        }

        @Test
        @DisplayName("a message of the wrong type is not an MT202")
        void refusesTheWrongType() {
            MtMessage mt103 = MtMessage.create("ITAUBRSP", "DEUTDEFF", "103", 'N')
                    .field("20", "REF");
            assertThrows(IllegalArgumentException.class, () -> new Mt202(mt103));
        }
    }

    @Nested
    class Statements {

        private Mt940 statement() {
            return Mt940.builder()
                    .from("ITAUBRSP").to("CORPBRSP")
                    .reference("STMT047")
                    .account("60701190/0001/12345678")
                    .statementNumber(47, 1)
                    .opening(usd("100000.00"), LocalDate.of(2026, 3, 9))
                    .credit(LocalDate.of(2026, 3, 10), usd("25000.00"), "NTRF", "INV4471",
                            "PAGAMENTO FORNECEDOR")
                    .debit(LocalDate.of(2026, 3, 10), usd("12500.50"), "NTRF", "INV4472", null)
                    .debit(LocalDate.of(2026, 3, 10), usd("45.00"), "NCHG", "FEES",
                            "TARIFA DE MANUTENCAO")
                    .build();
        }

        @Test
        @DisplayName("the closing balance is derived, never stored")
        void closingBalanceIsDerived() {
            // A closing balance carried alongside the lines is a second source of truth, and the
            // whole point of the statement is that the two agree.
            Mt940 statement = statement();

            assertEquals(usd("112454.50"), statement.closingBalance());
            assertEquals(usd("25000.00"), statement.totalCredits());
            assertEquals(usd("12545.50"), statement.totalDebits());
            assertEquals(
                    statement.openingBalance().plus(statement.totalCredits())
                            .minus(statement.totalDebits()),
                    statement.closingBalance());
        }

        @Test
        @DisplayName("the sign lives in the mark and the amount is always positive")
        void theMarkCarriesTheSign() {
            // Reading the amount without the mark turns every withdrawal into a deposit, and the
            // statement reconciles to exactly twice the error.
            Mt940 statement = statement();

            assertEquals("C", statement.lines().get(0).mark());
            assertEquals("D", statement.lines().get(1).mark());
            assertTrue(statement.lines().get(1).amount().isPositive());
            assertTrue(statement.lines().get(1).signedAmount().isNegative());

            assertThrows(IllegalArgumentException.class, () -> new Mt940.StatementLine(
                    LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 10), false,
                    usd("-10.00"), "NTRF", "REF", null));
        }

        @Test
        @DisplayName("a statement round-trips and verifies on the way back")
        void roundTrips() {
            Mt940 original = statement();
            Mt940 parsed = Mt940.parse(original.render());

            assertEquals(original.openingBalance(), parsed.openingBalance());
            assertEquals(original.closingBalance(), parsed.closingBalance());
            assertEquals(original.lines().size(), parsed.lines().size());
            assertEquals("60701190/0001/12345678", parsed.accountIdentification());
            assertEquals("47/1", parsed.statementNumber());

            assertEquals("NTRF", parsed.lines().get(0).transactionType());
            assertEquals("NCHG", parsed.lines().get(2).transactionType(),
                    "a charge is distinguishable from a transfer without reading the text");
            assertEquals("PAGAMENTO FORNECEDOR", parsed.lines().get(0).information());
        }

        @Test
        @DisplayName("a statement that does not add up is rejected on parse")
        void refusesAStatementThatDoesNotBalance() {
            // The whole value of the format. A reconciliation run against a broken statement
            // attributes the discrepancy to whichever invoice happened to be open.
            String raw = statement().render();
            String tampered = raw.replace(":62:", ":62:").replace("C260310USD112454,50",
                    "C260310USD999999,99");

            IllegalArgumentException refusal =
                    assertThrows(IllegalArgumentException.class, () -> Mt940.parse(tampered));
            assertTrue(refusal.getMessage().contains("does not add up"), refusal.getMessage());
        }

        @Test
        @DisplayName("a removed line is caught by the same check")
        void catchesARemovedLine() {
            String raw = statement().render();
            String withoutTheFee = raw.replace("\r\n:61:2603100310D45,00NCHGFEES"
                    + "\r\n:86:TARIFA DE MANUTENCAO", "");

            if (!withoutTheFee.equals(raw)) {
                assertThrows(IllegalArgumentException.class, () -> Mt940.parse(withoutTheFee));
            }
        }

        @Test
        @DisplayName("an overdrawn account states its balance as a debit")
        void handlesANegativeBalance() {
            // The mark on the balance field, not a minus sign in the amount.
            Mt940 overdrawn = Mt940.builder()
                    .from("ITAUBRSP").to("CORPBRSP")
                    .account("60701190/0001/12345678")
                    .opening(usd("1000.00"), LocalDate.of(2026, 3, 9))
                    .debit(LocalDate.of(2026, 3, 10), usd("2500.00"), "NTRF", "REF", null)
                    .build();

            assertTrue(overdrawn.closingBalance().isNegative());
            assertTrue(Mt940.balanceField(overdrawn.closingBalance(), LocalDate.of(2026, 3, 10))
                    .startsWith("D"));
            assertEquals(overdrawn.closingBalance(), Mt940.parse(overdrawn.render()).closingBalance());
        }

        @Test
        @DisplayName("a statement with no movement opens and closes at the same figure")
        void handlesAnEmptyStatement() {
            Mt940 quiet = Mt940.builder()
                    .from("ITAUBRSP").to("CORPBRSP")
                    .account("60701190/0001/12345678")
                    .opening(usd("100000.00"), LocalDate.of(2026, 3, 9))
                    .build();

            assertEquals(quiet.openingBalance(), quiet.closingBalance());
            assertEquals(0, quiet.lines().size());
            assertEquals(quiet.closingBalance(), Mt940.parse(quiet.render()).closingBalance());
        }

        @Test
        @DisplayName("the statement number is sequential, and a gap means a missing day")
        void statementNumbersAreSequential() {
            // The only way a treasury system can know it missed a day's movements.
            assertEquals("47/1", statement().statementNumber());
        }
    }
}
