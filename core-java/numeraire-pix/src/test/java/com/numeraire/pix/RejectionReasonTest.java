package com.numeraire.pix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RejectionReasonTest {

    @Test
    @DisplayName("a rejection before settlement debits nobody")
    void beforeSettlementNeedsNoReturn() {
        RejectionReason reason = RejectionReason.INSUFFICIENT_FUNDS;

        assertEquals(RejectionReason.Stage.BEFORE_SETTLEMENT, reason.stage());
        assertFalse(reason.requiresReturn());
        assertFalse(reason.mayHaveDebitedPayer());
        assertTrue(reason.customerMessage().contains("Nenhum valor foi debitado"));
    }

    @Test
    @DisplayName("a blocked account settled first, so the money comes back as a second transaction")
    void blockedAccountOwesAReturn() {
        // The case that generates the support call: the customer sees the debit, sees no credit,
        // and a system reporting a plain failure is lying about where the money is.
        RejectionReason reason = RejectionReason.BLOCKED_ACCOUNT;

        assertEquals(RejectionReason.Stage.AFTER_SETTLEMENT, reason.stage());
        assertTrue(reason.requiresReturn());
        assertTrue(reason.mayHaveDebitedPayer());
        assertTrue(reason.customerMessage().contains("será devolvido"), reason.customerMessage());
    }

    @Test
    @DisplayName("a return is owed exactly when settlement already happened")
    void returnsFollowTheStage() {
        for (RejectionReason reason : RejectionReason.values()) {
            assertEquals(reason.stage() == RejectionReason.Stage.AFTER_SETTLEMENT,
                    reason.requiresReturn(), reason.toString());
        }
    }

    @Test
    @DisplayName("a timeout is neither settled nor unsettled and has to be reconciled")
    void timeoutIsTheHardCase() {
        // The receiver may have settled and failed to answer. Assuming it did not is how a payment
        // gets sent twice.
        RejectionReason timeout = RejectionReason.TIMEOUT;

        assertEquals(RejectionReason.Stage.UNCERTAIN, timeout.stage());
        assertTrue(timeout.mayHaveDebitedPayer());
        assertTrue(timeout.requiresReconciliation());
        // Not a return: nobody knows yet whether there is anything to return.
        assertFalse(timeout.requiresReturn());
        assertTrue(timeout.customerMessage().contains("verificação"), timeout.customerMessage());
    }

    @Test
    @DisplayName("only the uncertain stage needs a human")
    void reconciliationIsNarrow() {
        for (RejectionReason reason : RejectionReason.values()) {
            assertEquals(reason.stage() == RejectionReason.Stage.UNCERTAIN,
                    reason.requiresReconciliation(), reason.toString());
        }
    }

    @Test
    @DisplayName("a closed account is never worth retrying and insufficient funds is")
    void retriabilityIsAboutWhetherTheAnswerCanChange() {
        assertFalse(RejectionReason.CLOSED_CREDITOR_ACCOUNT.isRetriable());
        assertFalse(RejectionReason.INVALID_CREDITOR_ACCOUNT.isRetriable());
        assertFalse(RejectionReason.NO_MANDATE.isRetriable());

        assertTrue(RejectionReason.INSUFFICIENT_FUNDS.isRetriable());
        assertTrue(RejectionReason.LIMIT_EXCEEDED.isRetriable());
        assertTrue(RejectionReason.TIMEOUT.isRetriable());
    }

    @Test
    @DisplayName("fault says who can actually fix it")
    void faultIsAssigned() {
        // A wrong key is the payer's typing; a blocked account is the payee's problem; a regulatory
        // refusal belongs to the receiving institution and the payer can do nothing about it.
        assertEquals(RejectionReason.Fault.PAYER,
                RejectionReason.INVALID_CREDITOR_ACCOUNT.fault());
        assertEquals(RejectionReason.Fault.PAYEE, RejectionReason.BLOCKED_ACCOUNT.fault());
        assertEquals(RejectionReason.Fault.PAYEE_INSTITUTION,
                RejectionReason.REGULATORY_REASON.fault());
        assertEquals(RejectionReason.Fault.INFRASTRUCTURE, RejectionReason.TIMEOUT.fault());
    }

    @Test
    @DisplayName("Pix Automático refuses a collection nobody authorised")
    void noMandate() {
        RejectionReason reason = RejectionReason.NO_MANDATE;
        assertEquals("MD01", reason.code());
        assertEquals(RejectionReason.Fault.PAYEE, reason.fault());
        assertFalse(reason.requiresReturn(), "it never settled");
    }

    @Test
    @DisplayName("an unknown code goes to reconciliation rather than being assumed harmless")
    void unknownCodesFailSafe() {
        // Assuming no money moved is precisely what sends the payment a second time. Slow and
        // correct beats fast and wrong.
        assertTrue(RejectionReason.of("ZZ99").isEmpty());
        assertEquals(RejectionReason.Stage.UNCERTAIN, RejectionReason.stageOf("ZZ99"));
        assertEquals(RejectionReason.Stage.BEFORE_SETTLEMENT, RejectionReason.stageOf("AM04"));
    }

    @Test
    @DisplayName("every code is four characters and no two reasons collide")
    void theTableIsWellFormed() {
        Set<String> seen = new HashSet<>();
        for (RejectionReason reason : RejectionReason.values()) {
            assertEquals(4, reason.code().length(), reason.toString());
            assertTrue(seen.add(reason.code()), "duplicate " + reason.code());
            assertEquals(reason, RejectionReason.of(reason.code()).orElseThrow());
        }
    }

    @Test
    @DisplayName("every reason tells the customer where their money is")
    void everyMessageAccountsForTheMoney() {
        // Whichever branch it takes, the sentence says whether the payer was debited. That is the
        // only thing the customer actually wants to know.
        for (RejectionReason reason : RejectionReason.values()) {
            String message = reason.customerMessage();
            assertTrue(message.startsWith(reason.message()), message);
            assertTrue(message.contains("debitado") || message.contains("devolvido")
                            || message.contains("verificação"), message);
        }
    }
}
