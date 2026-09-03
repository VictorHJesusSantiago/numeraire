package com.numeraire.boleto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RegistrationTest {

    private static final LocalDate DUE = LocalDate.of(2026, 3, 10);

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static Barcode barcode(String amount) {
        return Barcode.of("341", DueDateFactor.of(DUE), brl(amount),
                "1234567890123456789012345");
    }

    private static Registration registered() {
        return Registration.of("NN-000471", barcode("1234.56"), DUE)
                .payer("52998224725", "Ana Ribeiro")
                .register();
    }

    @Test
    @DisplayName("a rewritten barcode matches nothing in the registry")
    void catchesARewrittenBarcode() {
        // The attack registration was made mandatory to stop: malware that rewrites the barcode in
        // an invoice on its way to the customer.
        Registration registration = Registration.of("NN-1", barcode("1234.56"), DUE)
                .amount(brl("1234.56"))
                .register();

        assertTrue(registration.barcodeMatchesRegistry());

        // The customer's machine altered the code to a different amount and beneficiary.
        Registration tampered = Registration.of("NN-2", barcode("9999.99"), DUE)
                .amount(brl("1234.56"))
                .register();

        assertFalse(tampered.barcodeMatchesRegistry(),
                "the registry is the authority, not the code");
    }

    @Test
    @DisplayName("the amount in the registry wins over the amount in the code")
    void registryWins() {
        Registration registration = registered();
        Registration.Answer answer = registration.mayPay(brl("9999.99"), DUE);

        assertTrue(answer.isRefused());
        assertEquals(Registration.Refusal.AMOUNT_MISMATCH, answer.refusal());
        assertEquals(brl("1234.56"), answer.amountDue(), "and it says what is actually owed");
    }

    @Test
    @DisplayName("a boleto is paid once, and the registry is where that is enforced")
    void paidOnce() {
        // Two paying banks reading the same barcode have no other way to know.
        Registration registration = registered();
        registration.pay(brl("1234.56"), DUE);

        assertEquals(Registration.Status.PAID, registration.status());

        Registration.Answer second = registration.mayPay(brl("1234.56"), DUE);
        assertEquals(Registration.Refusal.ALREADY_PAID, second.refusal());
        assertThrows(IllegalStateException.class, () -> registration.pay(brl("1234.56"), DUE));
    }

    @Test
    @DisplayName("a cancelled boleto cannot be paid, which registration makes possible")
    void cancellation() {
        Registration registration = registered();
        registration.cancel(DUE.minusDays(1), "pedido cancelado pelo cliente");

        assertEquals(Registration.Refusal.CANCELLED,
                registration.mayPay(brl("1234.56"), DUE).refusal());
    }

    @Test
    @DisplayName("a paid boleto cannot be cancelled afterwards")
    void cannotCancelAfterPayment() {
        Registration registration = registered();
        registration.pay(brl("1234.56"), DUE);

        assertThrows(IllegalStateException.class,
                () -> registration.cancel(DUE.plusDays(1), "too late"));
    }

    @Test
    @DisplayName("a charge with interest registers a range rather than an amount")
    void acceptanceRange() {
        // Used where the amount depends on the day. The range is registered so the paying bank can
        // check it -- without one, "any amount" is the same as no registered amount at all.
        Registration registration = Registration.of("NN-3", barcode("1000.00"), DUE)
                .acceptingBetween(brl("950.00"), brl("1100.00"))
                .register();

        assertTrue(registration.mayPay(brl("950.00"), DUE).payable());
        assertTrue(registration.mayPay(brl("1030.00"), DUE.plusDays(30)).payable());
        assertTrue(registration.mayPay(brl("1100.00"), DUE.plusDays(60)).payable());

        assertEquals(Registration.Refusal.AMOUNT_OUT_OF_RANGE,
                registration.mayPay(brl("949.99"), DUE).refusal());
        assertEquals(Registration.Refusal.AMOUNT_OUT_OF_RANGE,
                registration.mayPay(brl("1100.01"), DUE).refusal());
    }

    @Test
    @DisplayName("an empty acceptance range is refused")
    void rangeMustBeOrdered() {
        assertThrows(IllegalArgumentException.class, () -> Registration
                .of("NN-4", barcode("1000.00"), DUE)
                .acceptingBetween(brl("1100.00"), brl("950.00")));
    }

    @Test
    @DisplayName("a boleto stops being payable well after its due date")
    void expiry() {
        Registration registration = registered();

        assertTrue(registration.mayPay(brl("1234.56"), DUE.plusDays(60)).payable(),
                "late but still payable");
        assertEquals(Registration.Refusal.EXPIRED,
                registration.mayPay(brl("1234.56"), DUE.plusDays(61)).refusal());
    }

    @Test
    @DisplayName("an explicitly expired boleto is refused too")
    void explicitExpiry() {
        Registration registration = registered();
        registration.expire(DUE.plusDays(30));

        assertEquals(Registration.Refusal.EXPIRED,
                registration.mayPay(brl("1234.56"), DUE.plusDays(31)).refusal());
        assertThrows(IllegalStateException.class, () -> registration.expire(DUE.plusDays(32)));
    }

    @Test
    @DisplayName("the payer and the history are recorded")
    void recordsWhatHappened() {
        Registration registration = registered();
        registration.pay(brl("1234.56"), DUE);

        assertEquals("Ana Ribeiro", registration.payerName().orElseThrow());
        assertEquals("52998224725", registration.payerDocument().orElseThrow());
        assertEquals(DUE, registration.paidOn().orElseThrow());
        assertEquals(brl("1234.56"), registration.paidAmount().orElseThrow());
        assertEquals(2, registration.history().size());
    }
}
