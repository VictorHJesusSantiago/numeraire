package com.numeraire.sepa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.document.Iban;
import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.common.time.BusinessCalendar;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SepaTest {

    private static final LocalDate SIGNED = LocalDate.of(2026, 1, 15);
    private static final LocalDate DUE = LocalDate.of(2026, 3, 10);

    private static Money eur(String amount) {
        return Money.of(amount, Currencies.EUR);
    }

    private static Mandate mandate() {
        return Mandate.builder()
                .reference("UMR-2026-000471")
                .creditorIdentifier("DE98ZZZ09999999999")
                .debtor("Hans Mueller", Iban.of("DE89370400440532013000"))
                .signedOn(SIGNED)
                .build();
    }

    @Nested
    class Mandates {

        @Test
        @DisplayName("the first collection is FRST and every later one is RCUR")
        void sequenceFollowsHistory() {
            // A system that sends FRST every time works until the debtor's bank starts checking,
            // and then every collection fails at once.
            Mandate mandate = mandate();
            assertEquals(SequenceType.FRST, mandate.nextSequenceType());

            mandate.recordCollection(DUE, SequenceType.FRST);
            assertEquals(SequenceType.RCUR, mandate.nextSequenceType());

            assertTrue(mandate.mayCollect(DUE.plusMonths(1), SequenceType.FRST,
                    DUE.plusMonths(1).minusDays(20)).isRefused(), "FRST twice is refused");
            assertTrue(mandate.mayCollect(DUE.plusMonths(1), SequenceType.RCUR,
                    DUE.plusMonths(1).minusDays(20)).allowed());
        }

        @Test
        @DisplayName("RCUR on a mandate that has never been collected is refused")
        void recurringNeedsAFirst() {
            Mandate.CollectionDecision decision =
                    mandate().mayCollect(DUE, SequenceType.RCUR, DUE.minusDays(20));

            assertTrue(decision.isRefused());
            assertTrue(decision.problems().stream()
                    .anyMatch(problem -> problem.contains("the first is FRST")),
                    decision.problems().toString());
        }

        @Test
        @DisplayName("a mandate dies after 36 months without a collection, not on a stated date")
        void mandatesLapseThroughInactivity() {
            // A creditor who bills annually and skips a year has a dead mandate, and discovers it
            // when the collection is rejected.
            Mandate mandate = mandate();
            assertEquals(SIGNED.plusMonths(36), mandate.dormantAfter());

            assertFalse(mandate.isDormantOn(SIGNED.plusMonths(36)));
            assertTrue(mandate.isDormantOn(SIGNED.plusMonths(36).plusDays(1)));

            // A collection restarts the clock from the collection, not from signature.
            mandate.recordCollection(LocalDate.of(2027, 6, 1), SequenceType.FRST);
            assertEquals(LocalDate.of(2030, 6, 1), mandate.dormantAfter());
        }

        @Test
        @DisplayName("a lapsed mandate cannot be collected on, and says why")
        void lapsedMandatesRefuse() {
            Mandate mandate = mandate();
            LocalDate tooLate = SIGNED.plusMonths(40);

            Mandate.CollectionDecision decision =
                    mandate.mayCollect(tooLate, SequenceType.FRST, tooLate.minusDays(20));
            assertTrue(decision.isRefused());
            assertTrue(decision.problems().stream()
                    .anyMatch(problem -> problem.contains("lapsed")), decision.problems().toString());
            assertThrows(IllegalStateException.class, decision::require);
        }

        @Test
        @DisplayName("the debtor must be pre-notified, fourteen days by default")
        void prenotificationIsRequired() {
            // A debtor given fourteen days can refuse cheaply; a debtor surprised by a debit
            // refunds instead, which costs the creditor the amount rather than a fee.
            Mandate mandate = mandate();
            assertEquals(14, mandate.prenotificationDays());

            assertTrue(mandate.mayCollect(DUE, SequenceType.FRST, DUE.minusDays(14)).allowed());
            assertTrue(mandate.mayCollect(DUE, SequenceType.FRST, DUE.minusDays(13)).isRefused());
            assertTrue(mandate.mayCollect(DUE, SequenceType.FRST, null).isRefused());
        }

        @Test
        @DisplayName("a shorter pre-notification period has to be agreed in the mandate")
        void prenotificationCanBeAgreed() {
            Mandate quick = Mandate.builder()
                    .reference("UMR-2").creditorIdentifier("DE98ZZZ09999999999")
                    .debtor("Hans Mueller", Iban.of("DE89370400440532013000"))
                    .signedOn(SIGNED).prenotification(2)
                    .build();

            assertTrue(quick.mayCollect(DUE, SequenceType.FRST, DUE.minusDays(2)).allowed());
            assertTrue(quick.mayCollect(DUE, SequenceType.FRST, DUE.minusDays(1)).isRefused());
        }

        @Test
        @DisplayName("a one-off mandate is consumed by its collection")
        void oneOffMandatesAreConsumed() {
            // A second collection is not a sequencing error to correct -- there is no mandate left
            // to correct it against.
            Mandate oneOff = Mandate.builder()
                    .reference("UMR-3").creditorIdentifier("DE98ZZZ09999999999")
                    .debtor("Hans Mueller", Iban.of("DE89370400440532013000"))
                    .signedOn(SIGNED).oneOff()
                    .build();

            assertEquals(SequenceType.OOFF, oneOff.nextSequenceType());
            assertTrue(oneOff.mayCollect(DUE, SequenceType.OOFF, DUE.minusDays(20)).allowed());

            oneOff.recordCollection(DUE, SequenceType.OOFF);
            assertTrue(oneOff.isCancelled());
            assertTrue(oneOff.mayCollect(DUE.plusMonths(1), SequenceType.OOFF,
                    DUE.plusMonths(1).minusDays(20)).isRefused());
        }

        @Test
        @DisplayName("a cancelled mandate is never revived")
        void cancellationIsFinal() {
            Mandate mandate = mandate();
            mandate.cancel(LocalDate.of(2026, 2, 1));

            Mandate.CollectionDecision decision =
                    mandate.mayCollect(DUE, SequenceType.FRST, DUE.minusDays(20));
            assertTrue(decision.problems().stream()
                    .anyMatch(problem -> problem.contains("cannot be revived")),
                    decision.problems().toString());
        }

        @Test
        @DisplayName("every problem is reported, not just the first")
        void reportsEveryProblem() {
            // A creditor fixing one problem and resubmitting into another is two rejections and
            // two fees.
            Mandate mandate = mandate();
            Mandate.CollectionDecision decision = mandate.mayCollect(
                    SIGNED.plusMonths(40), SequenceType.RCUR, null);

            assertTrue(decision.problems().size() >= 3, decision.problems().toString());
        }

        @Test
        @DisplayName("the mandate reference is capped at 35 characters")
        void referenceHasALimit() {
            assertThrows(IllegalArgumentException.class,
                    () -> Mandate.builder().reference("X".repeat(36)));
        }
    }

    @Nested
    class TheFiveWaysBack {

        @Test
        @DisplayName("they differ in who starts them and when")
        void eachIsADifferentEvent() {
            assertEquals(RTransaction.Initiator.DEBTOR_BANK, RTransaction.REJECT.initiator());
            assertEquals(RTransaction.Initiator.DEBTOR, RTransaction.REFUSAL.initiator());
            assertEquals(RTransaction.Initiator.CREDITOR, RTransaction.REVOCATION.initiator());
            assertEquals(RTransaction.Initiator.DEBTOR_BANK, RTransaction.RETURN.initiator());
            assertEquals(RTransaction.Initiator.DEBTOR, RTransaction.REFUND.initiator());
            assertEquals(RTransaction.Initiator.CREDITOR, RTransaction.REVERSAL.initiator());
        }

        @Test
        @DisplayName("before settlement no money comes back, because none moved")
        void timingDecidesTheCost() {
            // The difference that matters to a creditor's cash position: a rejection costs a fee,
            // a refund costs the amount.
            assertFalse(RTransaction.REJECT.movesMoneyBack());
            assertFalse(RTransaction.REFUSAL.movesMoneyBack());
            assertFalse(RTransaction.REVOCATION.movesMoneyBack());
            assertTrue(RTransaction.RETURN.movesMoneyBack());
            assertTrue(RTransaction.REFUND.movesMoneyBack());
            assertTrue(RTransaction.REVERSAL.movesMoneyBack());
        }

        @Test
        @DisplayName("the refund window is eight weeks, and thirteen months when unauthorised")
        void refundWindows() {
            // The eight-week refund is unconditional: no reason given and no right of appeal. It is
            // why direct debit is used for utilities and almost never for anything disputable.
            LocalDate settled = LocalDate.of(2026, 3, 10);

            assertTrue(RTransaction.REFUND.isAvailableOn(settled, settled.plusDays(56), false));
            assertFalse(RTransaction.REFUND.isAvailableOn(settled, settled.plusDays(57), false));

            assertTrue(RTransaction.REFUND.isAvailableOn(settled, settled.plusDays(395), true));
            assertFalse(RTransaction.REFUND.isAvailableOn(settled, settled.plusDays(396), true));

            assertEquals(settled.plusDays(56), RTransaction.REFUND.deadline(settled, false));
            assertEquals(settled.plusDays(395), RTransaction.REFUND.deadline(settled, true));
        }

        @Test
        @DisplayName("only the unauthorised refund puts the burden on the creditor")
        void mandateEvidence() {
            // The reason a stable mandate reference matters: a creditor who cannot produce the
            // mandate the debit was taken under loses.
            assertTrue(RTransaction.REFUND.requiresMandateEvidence(true));
            assertFalse(RTransaction.REFUND.requiresMandateEvidence(false));
            assertFalse(RTransaction.RETURN.requiresMandateEvidence(true));
        }

        @Test
        @DisplayName("a refusal or a refund may not simply be resubmitted")
        void resubmissionRules() {
            // Resubmitting after the debtor said no is what gets a creditor removed from the scheme.
            assertTrue(RTransaction.REJECT.allowsResubmission());
            assertTrue(RTransaction.REVOCATION.allowsResubmission());
            assertFalse(RTransaction.REFUSAL.allowsResubmission());
            assertFalse(RTransaction.REFUND.allowsResubmission());
            assertFalse(RTransaction.RETURN.allowsResubmission());
        }

        @Test
        @DisplayName("the return window is five days from settlement")
        void returnWindow() {
            LocalDate settled = LocalDate.of(2026, 3, 10);
            assertTrue(RTransaction.RETURN.isAvailableOn(settled, settled.plusDays(5), false));
            assertFalse(RTransaction.RETURN.isAvailableOn(settled, settled.plusDays(6), false));
            assertFalse(RTransaction.RETURN.isAvailableOn(settled, settled.minusDays(1), false));
        }
    }

    @Nested
    class Collections {

        private DirectDebit collection() {
            return DirectDebit.of("E2E-0001", mandate(), eur("49.90"), DUE, SequenceType.FRST);
        }

        @Test
        @DisplayName("SEPA settles in euro and nothing else")
        void euroOnly() {
            // A collection in another currency is not a SEPA direct debit at all.
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> DirectDebit.of("E2E", mandate(), Money.of("49.90", Currencies.USD),
                            DUE, SequenceType.FRST));
            assertTrue(refusal.getMessage().contains("not a SEPA direct debit"),
                    refusal.getMessage());
        }

        @Test
        @DisplayName("the lead time is business days on the TARGET2 calendar")
        void leadTimeUsesTheSettlementCalendar() {
            // Counting calendar days over Easter says a Friday submission makes a Tuesday
            // collection, and it does not.
            BusinessCalendar target2 = BusinessCalendar.target2(2026, 2026);

            // Easter 2026 is 5 April, so Good Friday is the 3rd and Easter Monday the 6th.
            DirectDebit afterEaster = DirectDebit.of(
                    "E2E-EASTER", mandate(), eur("10.00"), LocalDate.of(2026, 4, 7),
                    SequenceType.FRST);

            LocalDate latest = afterEaster.latestSubmission(target2);
            assertTrue(target2.isBusinessDay(latest), latest + " must be a settlement day");
            assertTrue(latest.isBefore(LocalDate.of(2026, 4, 3)),
                    "the deadline falls before the Easter closure, not inside it: " + latest);
        }

        @Test
        @DisplayName("a settled collection records the collection against its mandate")
        void settlementKeepsTheMandateAlive() {
            DirectDebit collection = collection();
            Mandate mandate = collection.mandate();

            assertFalse(mandate.everCollected());
            collection.settle(DUE);

            assertEquals(DirectDebit.Status.SETTLED, collection.status());
            assertTrue(mandate.everCollected());
            assertEquals(DUE.plusMonths(36), mandate.dormantAfter());
        }

        @Test
        @DisplayName("a collection can be undone once, and only once")
        void undoIsOnce() {
            // A second R-transaction on an already-undone collection debits the creditor twice for
            // one mistake.
            DirectDebit collection = collection();
            collection.settle(DUE);
            collection.undo(RTransaction.REFUND, DUE.plusDays(10), false, "cliente pediu");

            assertEquals(DirectDebit.Status.UNDONE, collection.status());
            assertEquals(RTransaction.REFUND, collection.undoneBy().orElseThrow());

            IllegalStateException refusal = assertThrows(IllegalStateException.class,
                    () -> collection.undo(RTransaction.RETURN, DUE.plusDays(11), false, "again"));
            assertTrue(refusal.getMessage().contains("debit the creditor twice"),
                    refusal.getMessage());
        }

        @Test
        @DisplayName("an undo outside its window is refused with the deadline named")
        void windowsAreEnforced() {
            DirectDebit collection = collection();
            collection.settle(DUE);

            IllegalStateException refusal = assertThrows(IllegalStateException.class,
                    () -> collection.undo(RTransaction.REFUND, DUE.plusDays(57), false, "late"));
            assertTrue(refusal.getMessage().contains(DUE.plusDays(56).toString()),
                    refusal.getMessage());

            // And the same request inside the thirteen-month unauthorised window succeeds.
            collection.undo(RTransaction.REFUND, DUE.plusDays(57), true, "no mandate");
            assertEquals(DirectDebit.Status.UNDONE, collection.status());
        }

        @Test
        @DisplayName("a before-settlement reason cannot undo a settled collection, and the reverse")
        void timingIsEnforcedBothWays() {
            DirectDebit collection = collection();

            assertThrows(IllegalArgumentException.class,
                    () -> collection.stop(RTransaction.REFUND, DUE.minusDays(1), "wrong kind"));

            collection.settle(DUE);
            assertThrows(IllegalArgumentException.class,
                    () -> collection.undo(RTransaction.REJECT, DUE.plusDays(1), false, "wrong kind"));
        }

        @Test
        @DisplayName("the B2B scheme has no refund at all")
        void businessToBusinessHasNoRefund() {
            // The debtor's bank verifies the mandate before settling, and once settled the money is
            // gone. That is why it is only available to companies: the protection is removed, and a
            // consumer cannot waive it.
            DirectDebit b2b = DirectDebit.businessToBusiness(
                    "E2E-B2B", mandate(), eur("15000.00"), DUE, SequenceType.FRST);
            b2b.settle(DUE);

            IllegalStateException refusal = assertThrows(IllegalStateException.class,
                    () -> b2b.undo(RTransaction.REFUND, DUE.plusDays(10), false, "changed my mind"));
            assertTrue(refusal.getMessage().contains("no refund"), refusal.getMessage());

            // A return by the bank is still possible within its own window.
            b2b.undo(RTransaction.RETURN, DUE.plusDays(3), false, "conta encerrada");
            assertEquals(DirectDebit.Status.UNDONE, b2b.status());
        }

        @Test
        @DisplayName("the creditor's money is not final until the refund window closes")
        void fundsAreNotFinalOnSettlement() {
            // Eight weeks after the debit, not the debit date -- which is why direct debit revenue
            // cannot be recognised immediately.
            DirectDebit collection = collection();
            assertTrue(collection.fundsFinalOn().isEmpty(), "nothing is final before settlement");

            collection.settle(DUE);
            assertEquals(DUE.plusDays(56), collection.fundsFinalOn().orElseThrow());

            DirectDebit b2b = DirectDebit.businessToBusiness(
                    "E2E-B2B", mandate(), eur("100.00"), DUE, SequenceType.FRST);
            b2b.settle(DUE);
            assertEquals(DUE.plusDays(5), b2b.fundsFinalOn().orElseThrow(),
                    "B2B money is final in five days, not eight weeks");
        }

        @Test
        @DisplayName("a stopped collection never settles")
        void stoppingIsTerminal() {
            DirectDebit collection = collection();
            collection.stop(RTransaction.REFUSAL, DUE.minusDays(1), "cliente recusou");

            assertEquals(DirectDebit.Status.STOPPED, collection.status());
            assertFalse(collection.isComplete());
            assertThrows(IllegalStateException.class, () -> collection.settle(DUE));
        }
    }
}
