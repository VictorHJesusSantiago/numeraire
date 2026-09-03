package com.numeraire.lending;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.regulatory.ExpectedCreditLoss;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RestructuringTest {

    private static final LocalDate GRANTED = LocalDate.of(2026, 3, 10);

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static Restructuring loan() {
        return new Restructuring(brl("250000.00"), LocalDate.of(2036, 3, 10));
    }

    @Nested
    class Forbearance {

        @Test
        @DisplayName("a restructuring for difficulty does not return the loan to stage 1")
        void noImmediateReturn() {
            // The tempting answer is yes: the borrower is up to date, the arrears are gone, and the
            // provision can be released. That is extend and pretend.
            Restructuring loan = loan();
            assertTrue(loan.restructure(GRANTED, Restructuring.Reason.FINANCIAL_DIFFICULTY,
                    "prazo estendido de 10 para 15 anos"));

            assertEquals(ExpectedCreditLoss.Stage.UNDERPERFORMING, loan.stage(GRANTED));
            assertTrue(loan.isInProbation(GRANTED));
            assertFalse(loan.releasesProvision());
        }

        @Test
        @DisplayName("probation is two years and the loan performs only after it")
        void probationLength() {
            Restructuring loan = loan();
            loan.restructure(GRANTED, Restructuring.Reason.FINANCIAL_DIFFICULTY, "carencia");

            assertEquals(GRANTED.plusMonths(24), loan.probationEnds().orElseThrow());
            assertEquals(ExpectedCreditLoss.Stage.UNDERPERFORMING,
                    loan.stage(GRANTED.plusMonths(23)));
            assertEquals(ExpectedCreditLoss.Stage.PERFORMING,
                    loan.stage(GRANTED.plusMonths(24)));
        }

        @Test
        @DisplayName("a missed payment during probation restarts the clock")
        void missedPaymentRestarts() {
            Restructuring loan = loan();
            loan.restructure(GRANTED, Restructuring.Reason.FINANCIAL_DIFFICULTY, "carencia");
            loan.missedPaymentInProbation(GRANTED.plusMonths(18));

            assertEquals(GRANTED.plusMonths(18).plusMonths(24),
                    loan.probationEnds().orElseThrow());
            assertEquals(ExpectedCreditLoss.Stage.UNDERPERFORMING,
                    loan.stage(GRANTED.plusMonths(30)));
        }

        @Test
        @DisplayName("a second rescue within the probation makes it impaired, whatever the payments")
        void twoRescuesMeansImpaired() {
            // Two rescues in two years is a borrower who cannot pay, and the concession is the
            // evidence.
            Restructuring loan = loan();
            loan.restructure(GRANTED, Restructuring.Reason.FINANCIAL_DIFFICULTY, "primeira");
            loan.restructure(GRANTED.plusMonths(10), Restructuring.Reason.FINANCIAL_DIFFICULTY,
                    "segunda");

            assertEquals(2, loan.forbearanceCount());
            assertEquals(ExpectedCreditLoss.Stage.IMPAIRED, loan.stage(GRANTED.plusMonths(11)));
            assertEquals(ExpectedCreditLoss.Stage.IMPAIRED, loan.stage(GRANTED.plusYears(10)),
                    "and it stays impaired");
        }

        @Test
        @DisplayName("a commercial renegotiation is not forbearance and carries no probation")
        void commercialIsDifferent() {
            // Refinancing at a better rate to keep a good customer is not forbearance. Classifying
            // forbearance as commercial to avoid the probation is what this distinction makes
            // visible.
            Restructuring loan = loan();
            assertFalse(loan.restructure(GRANTED, Restructuring.Reason.COMMERCIAL,
                    "taxa reduzida para reter o cliente"));

            assertFalse(loan.isInProbation(GRANTED));
            assertEquals(ExpectedCreditLoss.Stage.PERFORMING, loan.stage(GRANTED));
            assertEquals(0, loan.forbearanceCount());
            assertFalse(Restructuring.Reason.COMMERCIAL.isForbearance());
        }

        @Test
        @DisplayName("two commercial renegotiations do not impair the loan")
        void commercialDoesNotAccumulate() {
            Restructuring loan = loan();
            loan.restructure(GRANTED, Restructuring.Reason.COMMERCIAL, "primeira");
            loan.restructure(GRANTED.plusMonths(6), Restructuring.Reason.COMMERCIAL, "segunda");

            assertEquals(ExpectedCreditLoss.Stage.PERFORMING, loan.stage(GRANTED.plusMonths(7)));
        }

        @Test
        @DisplayName("a loan not in probation cannot miss a payment in one")
        void probationMustExist() {
            assertThrows(IllegalStateException.class,
                    () -> loan().missedPaymentInProbation(GRANTED));
        }
    }

    @Nested
    class WriteOff {

        @Test
        @DisplayName("a write-off follows a year past due with no prospect of recovery")
        void threshold() {
            Restructuring loan = loan();

            assertThrows(IllegalStateException.class, () -> loan.writeOff(GRANTED, 200));
            loan.writeOff(GRANTED, 360);

            assertTrue(loan.isWrittenOff());
            assertEquals(GRANTED, loan.writtenOffOn().orElseThrow());
        }

        @Test
        @DisplayName("a write-off is an accounting act, not a forgiveness")
        void debtSurvives() {
            // Treating it as cancellation loses the bank its claim.
            Restructuring loan = loan();
            loan.writeOff(GRANTED, 400);

            assertTrue(loan.debtSurvivesWriteOff());
        }

        @Test
        @DisplayName("a recovery afterwards is income, not a reversal")
        void recoveryIsIncome() {
            // The asset is gone from the balance sheet and what comes in afterwards is a gain in
            // the period it arrives.
            Restructuring loan = loan();
            loan.writeOff(GRANTED, 400);
            loan.recover(GRANTED.plusMonths(6), brl("30000.00"));

            assertEquals(brl("30000.00"), loan.recoveredAmount());
            assertEquals(brl("220000.00"), loan.netLoss());
            assertTrue(loan.isWrittenOff(), "and the loan stays written off");
        }

        @Test
        @DisplayName("a payment on a live loan is a payment, not a recovery")
        void recoveryNeedsAWriteOff() {
            assertThrows(IllegalStateException.class,
                    () -> loan().recover(GRANTED, brl("1000.00")));
        }

        @Test
        @DisplayName("a written-off loan is not restructured")
        void noRestructuringAfterWriteOff() {
            Restructuring loan = loan();
            loan.writeOff(GRANTED, 400);

            IllegalStateException refusal = assertThrows(IllegalStateException.class,
                    () -> loan.restructure(GRANTED.plusDays(1),
                            Restructuring.Reason.FINANCIAL_DIFFICULTY, "tarde demais"));
            assertTrue(refusal.getMessage().contains("debt survives"), refusal.getMessage());
        }

        @Test
        @DisplayName("a written-off loan is impaired and stays so")
        void staysImpaired() {
            Restructuring loan = loan();
            loan.writeOff(GRANTED, 400);

            assertEquals(ExpectedCreditLoss.Stage.IMPAIRED, loan.stage(GRANTED.plusYears(5)));
        }

        @Test
        @DisplayName("every event is kept, which is what an auditor reads")
        void historyIsKept() {
            Restructuring loan = loan();
            loan.restructure(GRANTED, Restructuring.Reason.FINANCIAL_DIFFICULTY, "carencia");
            loan.missedPaymentInProbation(GRANTED.plusMonths(6));
            loan.writeOff(GRANTED.plusMonths(20), 400);
            loan.recover(GRANTED.plusMonths(26), brl("5000.00"));

            assertEquals(4, loan.events().size());
            assertEquals(Restructuring.Event.Kind.RECOVERED, loan.events().get(3).kind());
        }
    }
}
