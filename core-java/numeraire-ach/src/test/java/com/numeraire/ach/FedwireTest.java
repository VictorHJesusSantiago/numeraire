package com.numeraire.ach;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.ach.fedwire.FedwireMessage;
import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FedwireTest {

    private static Money usd(String amount) {
        return Money.of(amount, Currencies.USD);
    }

    private static FedwireMessage wire() {
        return FedwireMessage.builder()
                .reference("WIRE-20260310-001")
                .from("021000021", "AURORA HOLDINGS LLC")
                .to("121000248", "PACIFIC PROPERTIES INC", "4455667788")
                .amount(usd("850000.00"))
                .valueDate(LocalDate.of(2026, 3, 10))
                .note("PURCHASE 1420 MARKET ST")
                .imad("20260310B1QGC01C001234")
                .build();
    }

    @Test
    @DisplayName("a settled wire cannot be recalled, which is the whole difference from ACH")
    void finalityIsThePoint() {
        // Irrevocable as a matter of law rather than of the receiving bank's policy. There is no
        // return code and no dispute window.
        FedwireMessage transfer = wire();

        assertFalse(transfer.isRecallable());
        assertTrue(transfer.recoveryPath().contains("beneficiary's agreement"));
        assertTrue(transfer.recoveryPath().contains("no return code"));
    }

    @Test
    @DisplayName("the contrast with ACH is the reason wire fraud pays")
    void wireAgainstAch() {
        // An ACH debit against a consumer comes back for sixty days. A wire never does. The
        // attacker needs the money to move once.
        assertEquals(60, ReturnCode.R10.window().days());
        assertFalse(wire().isRecallable());
    }

    @Test
    @DisplayName("the customer cut-off is an hour before the system closes")
    void customerCutOff() {
        // A payment instructed at 18:30 is inside the operating window and outside the customer
        // window, and it does not settle that day.
        FedwireMessage customer = wire();
        assertEquals(LocalTime.of(18, 0), customer.cutOff());

        assertTrue(customer.settlesOn(LocalTime.of(17, 59)));
        assertFalse(customer.settlesOn(LocalTime.of(18, 30)));

        FedwireMessage bank = FedwireMessage.builder()
                .reference("BANK-001")
                .type(FedwireMessage.TypeCode.BANK_TRANSFER)
                .from("021000021", null)
                .to("121000248", null, null)
                .amount(usd("50000000.00"))
                .valueDate(LocalDate.of(2026, 3, 10))
                .build();

        assertEquals(LocalTime.of(19, 0), bank.cutOff());
        assertTrue(bank.settlesOn(LocalTime.of(18, 30)), "bank traffic has the later window");
    }

    @Test
    @DisplayName("the session opens the evening before")
    void opensTheEveningBefore() {
        assertTrue(wire().settlesOn(LocalTime.of(21, 30)));
        assertTrue(wire().settlesOn(LocalTime.of(23, 0)));
    }

    @Test
    @DisplayName("a customer transfer must name its beneficiary")
    void customerTransfersNameSomeone() {
        // A wire with no beneficiary is a bank transfer and should say so.
        assertThrows(IllegalArgumentException.class, () -> FedwireMessage.builder()
                .reference("W-1")
                .from("021000021", "X")
                .to("121000248", null, null)
                .amount(usd("100.00"))
                .valueDate(LocalDate.of(2026, 3, 10))
                .build());
    }

    @Test
    @DisplayName("the amount field holds twelve digits")
    void amountLimit() {
        assertThrows(IllegalArgumentException.class, () -> FedwireMessage.builder()
                .reference("W-2")
                .from("021000021", "X")
                .to("121000248", "Y", "1")
                .amount(usd("10000000000.00"))
                .valueDate(LocalDate.of(2026, 3, 10))
                .build());

        FedwireMessage largest = FedwireMessage.builder()
                .reference("W-3")
                .from("021000021", "X")
                .to("121000248", "Y", "1")
                .amount(usd("9999999999.99"))
                .valueDate(LocalDate.of(2026, 3, 10))
                .build();
        assertEquals(usd("9999999999.99"), largest.amount());
    }

    @Test
    @DisplayName("Fedwire settles in dollars and nothing else")
    void dollarsOnly() {
        assertThrows(IllegalArgumentException.class, () -> FedwireMessage.builder()
                .reference("W-4")
                .from("021000021", "X")
                .to("121000248", "Y", "1")
                .amount(Money.of("100.00", Currencies.EUR))
                .valueDate(LocalDate.of(2026, 3, 10))
                .build());
    }

    @Test
    @DisplayName("it renders in the tagged format the network carries")
    void renders() {
        String rendered = wire().render();

        assertTrue(rendered.contains("{2000}000085000000"), rendered);
        assertTrue(rendered.contains("{3100}021000021"), rendered);
        assertTrue(rendered.contains("{3400}121000248"), rendered);
        assertTrue(rendered.contains("{5000}AURORA HOLDINGS LLC"), rendered);
        assertTrue(rendered.contains("PACIFIC PROPERTIES INC"), rendered);
    }

    @Test
    @DisplayName("the IMAD is what a bank quotes when tracing a wire")
    void imad() {
        assertEquals("20260310B1QGC01C001234", wire().imad().orElseThrow());
        assertTrue(wire().tags().containsKey("1520"));
    }

    @Test
    @DisplayName("a routing number is nine digits on both sides")
    void routingNumbers() {
        assertThrows(IllegalArgumentException.class, () -> FedwireMessage.builder()
                .reference("W-5")
                .from("02100002", "X")
                .to("121000248", "Y", "1")
                .amount(usd("100.00"))
                .valueDate(LocalDate.of(2026, 3, 10))
                .build());
    }
}
