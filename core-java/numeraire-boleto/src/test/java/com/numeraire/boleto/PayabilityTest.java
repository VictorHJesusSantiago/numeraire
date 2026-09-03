package com.numeraire.boleto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PayabilityTest {

    private static final LocalDate DUE = LocalDate.of(2026, 3, 10);

    @Test
    @DisplayName("a registered boleto is payable anywhere within the window")
    void registeredAndInWindow() {
        assertTrue(Payability.of(true, DUE, DUE.minusDays(5)).isPayableAnywhere());
        assertTrue(Payability.of(true, DUE, DUE).isPayableAnywhere());
        assertTrue(Payability.of(true, DUE, DUE.plusDays(30)).isPayableAnywhere());
    }

    @Test
    @DisplayName("past thirty days it is the issuing bank only, and the customer is told why")
    void pastTheWindow() {
        // The interbank settlement arrangement has a life, and past it the paying bank has no route
        // to settle with the beneficiary's bank.
        Payability late = Payability.of(true, DUE, DUE.plusDays(31));

        assertEquals(Payability.Where.ISSUING_BANK_ONLY, late.where());
        assertTrue(late.isPayable());
        assertFalse(late.isPayableAnywhere());
        assertTrue(late.reason().contains("settlement window"), late.reason());
        assertTrue(late.customerMessage().contains("banco emissor"));
    }

    @Test
    @DisplayName("past sixty days it cannot be paid at all")
    void pastPayability() {
        Payability expired = Payability.of(true, DUE, DUE.plusDays(61));

        assertEquals(Payability.Where.NOWHERE, expired.where());
        assertFalse(expired.isPayable());
        assertTrue(expired.customerMessage().contains("segunda via"));
    }

    @Test
    @DisplayName("an unregistered boleto is the issuing bank only, whatever the date")
    void unregisteredIsAlwaysRestricted() {
        // No registry to ask, so no other bank can know the amount is right or the boleto real.
        // This is the category that made barcode-rewriting fraud possible.
        assertEquals(Payability.Where.ISSUING_BANK_ONLY,
                Payability.of(false, DUE, DUE.minusDays(10)).where());
        assertEquals(Payability.Where.ISSUING_BANK_ONLY,
                Payability.of(false, DUE, DUE).where());

        assertTrue(Payability.of(false, DUE, DUE).reason().contains("boleto de proposta"));
    }

    @Test
    @DisplayName("a paid or cancelled boleto is payable nowhere")
    void terminalStates() {
        Barcode barcode = Barcode.of("341", DueDateFactor.of(DUE),
                Money.of("1234.56", Currencies.BRL), "1234567890123456789012345");

        Registration paid = Registration.of("NN-1", barcode, DUE).register();
        paid.pay(Money.of("1234.56", Currencies.BRL), DUE);
        assertEquals(Payability.Where.NOWHERE, Payability.of(paid, DUE).where());

        Registration cancelled = Registration.of("NN-2", barcode, DUE).register();
        cancelled.cancel(DUE.minusDays(1), "pedido cancelado");
        assertEquals(Payability.Where.NOWHERE, Payability.of(cancelled, DUE).where());
    }

    @Test
    @DisplayName("a registered boleto still open follows the date rules")
    void registeredFollowsTheDates() {
        Barcode barcode = Barcode.of("341", DueDateFactor.of(DUE),
                Money.of("1234.56", Currencies.BRL), "1234567890123456789012345");
        Registration registration = Registration.of("NN-3", barcode, DUE).register();

        assertTrue(Payability.of(registration, DUE).isPayableAnywhere());
        assertEquals(Payability.Where.ISSUING_BANK_ONLY,
                Payability.of(registration, DUE.plusDays(45)).where());
    }

    @Test
    @DisplayName("the customer is told something useful in every case")
    void customerMessages() {
        // A system that says only "this boleto is valid" leaves the customer at a counter being
        // told something different.
        for (LocalDate day : new LocalDate[] {
                DUE, DUE.plusDays(45), DUE.plusDays(90)}) {
            String message = Payability.of(true, DUE, day).customerMessage();
            assertFalse(message.isBlank());
            assertTrue(message.endsWith("."), message);
        }
    }
}
