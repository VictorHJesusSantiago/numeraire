package com.numeraire.spb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DirectDebitTest {

    private static final LocalDate DUE = LocalDate.of(2026, 3, 10);

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static DirectDebitAuthorisation authorisation() {
        return DirectDebitAuthorisation.builder()
                .id("auth-1")
                .biller("ENEL-SP", "Enel Distribuicao Sao Paulo")
                .customerReference("4471-8")
                .authorisedOn(LocalDate.of(2025, 6, 1))
                .limitPerCharge(brl("500.00"))
                .build();
    }

    @Test
    @DisplayName("a charge above the customer's own limit is refused before money moves")
    void theLimitStopsABrokenMeter() {
        // What stops a biller with a broken meter reading from taking a year's electricity in one
        // debit, which happens.
        DirectDebitAuthorisation.Charge charge = authorisation()
                .present("FAT-2026-03", brl("4800.00"), DUE, brl("10000.00"));

        assertEquals(DirectDebitAuthorisation.Outcome.REFUSED_LIMIT, charge.outcome());
        assertTrue(charge.detail().contains("500.00"));
    }

    @Test
    @DisplayName("an ordinary charge within the limit is paid")
    void ordinaryCharge() {
        DirectDebitAuthorisation.Charge charge = authorisation()
                .present("FAT-2026-03", brl("187.40"), DUE, brl("2000.00"));

        assertEquals(DirectDebitAuthorisation.Outcome.PAID, charge.outcome());
    }

    @Test
    @DisplayName("the authorisation lives at the bank, so an unauthorised charge never moves money")
    void authorisationIsUpstream() {
        // The structural difference from SEPA, where the creditor holds the mandate, the money
        // moves, and the customer reverses it afterwards.
        DirectDebitAuthorisation authorisation = authorisation();
        authorisation.cancel(DUE.minusDays(1));

        DirectDebitAuthorisation.Charge charge =
                authorisation.present("FAT-2026-03", brl("187.40"), DUE, brl("2000.00"));

        assertEquals(DirectDebitAuthorisation.Outcome.REFUSED_NOT_AUTHORISED, charge.outcome());
        assertFalse(authorisation.requiresDownstreamRefundRight(),
                "nothing was taken that the bank had not already checked");
    }

    @Test
    @DisplayName("the customer cancels at their own bank, without the biller's agreement")
    void cancellationIsTheCustomers() {
        DirectDebitAuthorisation authorisation = authorisation();
        authorisation.cancel(DUE);

        assertEquals(DirectDebitAuthorisation.Status.CANCELLED, authorisation.status());
        assertEquals(DUE, authorisation.cancelledOn().orElseThrow());
        assertThrows(IllegalStateException.class, authorisation::suspend);
    }

    @Test
    @DisplayName("suspending pauses collections without ending the authorisation")
    void suspension() {
        DirectDebitAuthorisation authorisation = authorisation();
        authorisation.suspend();

        assertEquals(DirectDebitAuthorisation.Outcome.REFUSED_NOT_AUTHORISED,
                authorisation.present("F1", brl("100.00"), DUE, brl("2000.00")).outcome());

        authorisation.resume();
        assertEquals(DirectDebitAuthorisation.Outcome.PAID,
                authorisation.present("F2", brl("100.00"), DUE, brl("2000.00")).outcome());
    }

    @Test
    @DisplayName("an opt-in authorisation holds every charge for the customer")
    void approvalEachTime() {
        DirectDebitAuthorisation authorisation = DirectDebitAuthorisation.builder()
                .id("auth-2")
                .biller("SABESP", "Sabesp")
                .authorisedOn(LocalDate.of(2025, 6, 1))
                .approvedEachTime()
                .build();

        DirectDebitAuthorisation.Charge held =
                authorisation.present("FAT-1", brl("92.30"), DUE, brl("2000.00"));

        assertEquals(DirectDebitAuthorisation.Outcome.AWAITING_APPROVAL, held.outcome());
        assertEquals(1, authorisation.awaitingApproval().size());

        DirectDebitAuthorisation.Charge approved =
                authorisation.approve("FAT-1", brl("2000.00"));
        assertEquals(DirectDebitAuthorisation.Outcome.PAID, approved.outcome());
        assertTrue(authorisation.awaitingApproval().isEmpty());
    }

    @Test
    @DisplayName("an approved charge still needs the money to be there")
    void approvalIsNotFunds() {
        DirectDebitAuthorisation authorisation = DirectDebitAuthorisation.builder()
                .id("auth-3").biller("X", "X")
                .authorisedOn(LocalDate.of(2025, 6, 1)).approvedEachTime().build();

        authorisation.present("F1", brl("500.00"), DUE, brl("2000.00"));
        DirectDebitAuthorisation.Charge settled = authorisation.approve("F1", brl("100.00"));

        assertEquals(DirectDebitAuthorisation.Outcome.REFUSED_INSUFFICIENT_FUNDS,
                settled.outcome());
    }

    @Test
    @DisplayName("approving something that is not held is refused")
    void approvalNeedsAHeldCharge() {
        assertThrows(IllegalArgumentException.class,
                () -> authorisation().approve("nothing", brl("100.00")));
    }

    @Test
    @DisplayName("insufficient funds refuses without the limit being involved")
    void insufficientFunds() {
        DirectDebitAuthorisation.Charge charge = authorisation()
                .present("FAT-1", brl("400.00"), DUE, brl("100.00"));

        assertEquals(DirectDebitAuthorisation.Outcome.REFUSED_INSUFFICIENT_FUNDS,
                charge.outcome());
    }

    @Test
    @DisplayName("every charge is kept, refused ones included")
    void historyIsKept() {
        DirectDebitAuthorisation authorisation = authorisation();
        authorisation.present("F1", brl("100.00"), DUE, brl("2000.00"));
        authorisation.present("F2", brl("900.00"), DUE, brl("2000.00"));

        assertEquals(2, authorisation.charges().size());
        assertEquals(DirectDebitAuthorisation.Outcome.REFUSED_LIMIT,
                authorisation.charges().get(1).outcome());
    }

    @Test
    @DisplayName("an authorisation with no limit accepts any amount the account covers")
    void noLimit() {
        DirectDebitAuthorisation unlimited = DirectDebitAuthorisation.builder()
                .id("auth-4").biller("X", "X").authorisedOn(LocalDate.of(2025, 6, 1)).build();

        assertTrue(unlimited.perChargeLimit().isEmpty());
        assertEquals(DirectDebitAuthorisation.Outcome.PAID,
                unlimited.present("F1", brl("99999.00"), DUE, brl("200000.00")).outcome());
    }
}
