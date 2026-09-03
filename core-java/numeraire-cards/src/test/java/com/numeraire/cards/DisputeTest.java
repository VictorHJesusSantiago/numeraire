package com.numeraire.cards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.cards.dispute.Authentication;
import com.numeraire.cards.dispute.ChargebackReason;
import com.numeraire.cards.dispute.Dispute;
import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class DisputeTest {

    private static final LocalDate BOUGHT = LocalDate.of(2026, 3, 1);

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static Dispute onlineFraud(Authentication authentication) {
        return new Dispute("TXN-0001", brl("450.00"), BOUGHT,
                ChargebackReason.FRAUD_CARD_NOT_PRESENT, authentication, false);
    }

    @Nested
    class LiabilityShift {

        @Test
        @DisplayName("authentication moves fraud liability to the issuer")
        void authenticationShifts() {
            // The entire commercial point of 3-D Secure. It is not a fraud control the industry
            // adopted because it works well; it is a liability allocation mechanism.
            Dispute authenticated = onlineFraud(Authentication.AUTHENTICATED);

            assertFalse(authenticated.merchantCarriesFraudLiability());
            assertTrue(authenticated.isWronglyAssigned(),
                    "this chargeback should not have reached the merchant");
        }

        @Test
        @DisplayName("an attempt shifts liability too, which merchants decline unnecessarily")
        void attemptedAlsoShifts() {
            // When the issuer does not participate or is down, the cardholder is not authenticated
            // at all and the liability shifts anyway. A merchant that treats an attempt as a
            // failure has refused a sale it could not have lost money on.
            Dispute attempted = onlineFraud(Authentication.ATTEMPTED);

            assertTrue(Authentication.ATTEMPTED.shiftsLiability());
            assertTrue(Authentication.ATTEMPTED.shouldProceed());
            assertFalse(attempted.merchantCarriesFraudLiability());
        }

        @Test
        @DisplayName("without authentication the merchant loses, whatever evidence it has")
        void noAuthenticationMeansNoShift() {
            assertTrue(onlineFraud(Authentication.NOT_ATTEMPTED).merchantCarriesFraudLiability());
            assertTrue(onlineFraud(Authentication.UNAVAILABLE).merchantCarriesFraudLiability());
            assertFalse(onlineFraud(Authentication.NOT_ATTEMPTED).isWronglyAssigned());
        }

        @Test
        @DisplayName("claiming an exemption takes the liability back")
        void exemptionsKeepTheLiability() {
            // The trade: fewer authentication steps, more chargebacks.
            assertFalse(Authentication.EXEMPTED.shiftsLiability());
            assertTrue(onlineFraud(Authentication.EXEMPTED).merchantCarriesFraudLiability());
        }

        @Test
        @DisplayName("a refused authentication says the transaction should not proceed")
        void failedAuthenticationStopsTheSale() {
            // A merchant that proceeds after an N is choosing to carry a risk the issuer has
            // explicitly refused.
            assertFalse(Authentication.FAILED.shouldProceed());
            assertFalse(Authentication.FAILED.shiftsLiability());
            assertTrue(onlineFraud(Authentication.FAILED).merchantCarriesFraudLiability());
        }

        @Test
        @DisplayName("3-D Secure moves fraud liability and nothing else")
        void authenticationDoesNotCoverDelivery() {
            // The surprise a merchant gets with its first 13.1: it authenticated, and it still owes
            // the money because the goods never arrived.
            Dispute notDelivered = new Dispute("TXN-0002", brl("450.00"), BOUGHT,
                    ChargebackReason.NOT_RECEIVED, Authentication.AUTHENTICATED, false);

            assertTrue(notDelivered.merchantCarriesFraudLiability());
            assertFalse(notDelivered.isWronglyAssigned());
            assertFalse(ChargebackReason.NOT_RECEIVED.shiftsWithAuthentication());
        }

        @Test
        @DisplayName("at a terminal the EMV shift decides counterfeit liability instead")
        void emvShiftAtTheTerminal() {
            Dispute counterfeit = new Dispute("TXN-0003", brl("450.00"), BOUGHT,
                    ChargebackReason.FRAUD_COUNTERFEIT, Authentication.NOT_ATTEMPTED, true);
            Dispute otherCardPresent = new Dispute("TXN-0004", brl("450.00"), BOUGHT,
                    ChargebackReason.FRAUD_CARD_PRESENT, Authentication.NOT_ATTEMPTED, true);

            assertFalse(counterfeit.merchantCarriesFraudLiability());
            assertTrue(otherCardPresent.merchantCarriesFraudLiability());
        }
    }

    @Nested
    class ReasonCodes {

        @Test
        @DisplayName("an authorisation chargeback has no realistic defence")
        void authorisationChargebacksAreNotDefensible() {
            // The merchant chose to proceed against a decline, and no evidence changes that.
            assertFalse(ChargebackReason.DECLINED_AUTHORISATION.isDefensible());
            assertFalse(ChargebackReason.NO_AUTHORISATION.isDefensible());
            assertTrue(ChargebackReason.NOT_RECEIVED.isDefensible());
            assertTrue(ChargebackReason.FRAUD_CARD_NOT_PRESENT.isDefensible());
        }

        @Test
        @DisplayName("proof of delivery answers non-delivery and proves nothing about fraud")
        void evidenceMustMatchTheReason() {
            // Proving the goods arrived proves nothing about who ordered them.
            assertTrue(ChargebackReason.NOT_RECEIVED.answeredByDeliveryEvidence());
            assertFalse(ChargebackReason.FRAUD_CARD_NOT_PRESENT.answeredByDeliveryEvidence());
        }

        @Test
        @DisplayName("the deadlines differ by group")
        void deadlinesDifferByGroup() {
            assertEquals(120, ChargebackReason.FRAUD_CARD_NOT_PRESENT.deadlineDays());
            assertEquals(120, ChargebackReason.NOT_RECEIVED.deadlineDays());
            assertEquals(75, ChargebackReason.DUPLICATE.deadlineDays());
            assertEquals(75, ChargebackReason.NO_AUTHORISATION.deadlineDays());
        }

        @Test
        @DisplayName("a chargeback raised after the deadline is refused")
        void deadlinesAreEnforced() {
            Dispute dispute = onlineFraud(Authentication.NOT_ATTEMPTED);

            IllegalStateException refusal = assertThrows(IllegalStateException.class,
                    () -> dispute.chargeback(BOUGHT.plusDays(121), brl("450.00")));
            assertTrue(refusal.getMessage().contains("120 days"), refusal.getMessage());

            dispute.chargeback(BOUGHT.plusDays(120), brl("450.00"));
            assertEquals(Dispute.Stage.CHARGEBACK, dispute.stage());
        }
    }

    @Nested
    class TheCycle {

        private Dispute charged() {
            Dispute dispute = onlineFraud(Authentication.AUTHENTICATED);
            dispute.chargeback(BOUGHT.plusDays(10), brl("450.00"));
            return dispute;
        }

        @Test
        @DisplayName("a missed deadline is a loss with no appeal")
        void missingTheWindowLoses() {
            // The single most important operational fact about disputes: most money lost to
            // chargebacks is lost because nobody answered in time, not on the merits.
            Dispute dispute = charged();
            LocalDate deadline = dispute.deadline().orElseThrow();

            assertEquals(BOUGHT.plusDays(40), deadline, "thirty days from the chargeback");
            assertEquals(30, dispute.daysRemaining(BOUGHT.plusDays(10)));

            IllegalStateException refusal = assertThrows(IllegalStateException.class,
                    () -> dispute.represent(deadline.plusDays(1), brl("450.00"), "late"));
            assertTrue(refusal.getMessage().contains("no appeal"), refusal.getMessage());

            dispute.timeOut(deadline.plusDays(1));
            assertEquals(Dispute.Outcome.TIMED_OUT, dispute.outcome().orElseThrow());
        }

        @Test
        @DisplayName("the merchant can answer for part of the amount")
        void partialRepresentment() {
            // A merchant that shipped three of four items can represent for the three, rather than
            // losing all four. Under-used.
            Dispute dispute = charged();
            dispute.represent(BOUGHT.plusDays(20), brl("337.50"), "three of four items delivered");

            assertEquals(Dispute.Stage.REPRESENTMENT, dispute.stage());
            assertEquals(brl("337.50"), dispute.disputedAmount().orElseThrow());
        }

        @Test
        @DisplayName("representing for more than was charged back is refused")
        void cannotRepresentForMore() {
            Dispute dispute = charged();
            assertThrows(IllegalArgumentException.class,
                    () -> dispute.represent(BOUGHT.plusDays(20), brl("500.00"), "too much"));
        }

        @Test
        @DisplayName("the whole cycle runs to a ruling")
        void fullCycle() {
            Dispute dispute = charged();
            dispute.represent(BOUGHT.plusDays(20), brl("450.00"), "3DS authenticated, AAV attached");
            dispute.preArbitration(BOUGHT.plusDays(30), "issuer disputes the authentication");
            dispute.arbitrate(BOUGHT.plusDays(35));
            dispute.rule(BOUGHT.plusDays(60), Dispute.Outcome.MERCHANT_WINS);

            assertEquals(Dispute.Stage.CLOSED, dispute.stage());
            assertEquals(Dispute.Outcome.MERCHANT_WINS, dispute.outcome().orElseThrow());
            assertEquals(5, dispute.history().size());
        }

        @Test
        @DisplayName("accepting is often the right answer and closes it immediately")
        void acceptingClosesIt() {
            Dispute dispute = charged();
            dispute.accept(BOUGHT.plusDays(12));

            assertEquals(Dispute.Outcome.ACCEPTED, dispute.outcome().orElseThrow());
            assertThrows(IllegalStateException.class,
                    () -> dispute.represent(BOUGHT.plusDays(13), brl("450.00"), "changed my mind"));
        }

        @Test
        @DisplayName("the stages cannot be taken out of order")
        void stagesAreOrdered() {
            Dispute dispute = onlineFraud(Authentication.AUTHENTICATED);
            assertThrows(IllegalStateException.class,
                    () -> dispute.represent(BOUGHT.plusDays(5), brl("450.00"), "nothing to answer"));

            dispute.chargeback(BOUGHT.plusDays(10), brl("450.00"));
            assertThrows(IllegalStateException.class,
                    () -> dispute.arbitrate(BOUGHT.plusDays(11)));
            assertThrows(IllegalStateException.class,
                    () -> dispute.chargeback(BOUGHT.plusDays(11), brl("450.00")));
        }

        @Test
        @DisplayName("a chargeback larger than the transaction is refused")
        void cannotChargeBackMoreThanWasCharged() {
            Dispute dispute = onlineFraud(Authentication.AUTHENTICATED);
            assertThrows(IllegalArgumentException.class,
                    () -> dispute.chargeback(BOUGHT.plusDays(10), brl("500.00")));
        }
    }

    @Nested
    class Economics {

        @Test
        @DisplayName("arbitration is irrational on a small ticket, however clearly right you are")
        void arbitrationCostsMoreThanItRecovers() {
            // The fee structure is deliberately punitive on both sides: the loser pays the filing
            // fee and the ruling fee both. The networks want the parties to settle.
            Money filingFee = brl("500.00");
            Money rulingFee = brl("250.00");

            Dispute small = new Dispute("TXN-SMALL", brl("50.00"), BOUGHT,
                    ChargebackReason.NOT_RECEIVED, Authentication.NOT_ATTEMPTED, false);
            small.chargeback(BOUGHT.plusDays(10), brl("50.00"));
            assertFalse(small.arbitrationIsWorthIt(filingFee, rulingFee),
                    "winning would cost more than the transaction");

            Dispute large = new Dispute("TXN-LARGE", brl("8000.00"), BOUGHT,
                    ChargebackReason.NOT_RECEIVED, Authentication.NOT_ATTEMPTED, false);
            large.chargeback(BOUGHT.plusDays(10), brl("8000.00"));
            assertTrue(large.arbitrationIsWorthIt(filingFee, rulingFee));
        }
    }
}
