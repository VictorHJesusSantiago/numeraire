package com.numeraire.swift;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class Mt942Test {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private static Money usd(String amount) {
        return Money.of(amount, Currencies.USD);
    }

    private static Mt942 interim() {
        return Mt942.builder()
                .from("ITAUBRSP").to("CORPBRSP")
                .reference("INT047")
                .account("60701190/0001/12345678")
                .statementNumber(47)
                .floorLimit(usd("1000.00"))
                .on(TODAY)
                .credit(TODAY, usd("25000.00"), "NTRF", "INV4471")
                .debit(TODAY, usd("12500.50"), "NTRF", "INV4472")
                .credit(TODAY, usd("3200.00"), "NTRF", "INV4473")
                .build();
    }

    @Test
    @DisplayName("there is no closing balance, because the day is not closed")
    void noClosingBalance() {
        // A system that invents one from the last line reports a figure the bank never sent.
        Mt942 statement = interim();

        assertFalse(statement.hasClosingBalance());
        assertFalse(statement.render().contains(":62F:"), statement.render());
        assertFalse(statement.render().contains(":60F:"));
    }

    @Test
    @DisplayName("the count and sum so far replace the balance")
    void summariesReplaceTheBalance() {
        Mt942 statement = interim();

        assertEquals(2, statement.credits().count());
        assertEquals(usd("28200.00"), statement.credits().total());
        assertEquals(1, statement.debits().count());
        assertEquals(usd("12500.50"), statement.debits().total());
        assertEquals(usd("15699.50"), statement.netMovement());
    }

    @Test
    @DisplayName("the floor limit is stated in the message rather than agreed offline")
    void floorIsInTheMessage() {
        // A treasury reconciling against its own records will find its small items missing, and
        // that is correct behaviour rather than a gap.
        Mt942 statement = interim();

        assertEquals(usd("1000.00"), statement.floorLimit());
        assertTrue(statement.render().contains(":34F:USD1000,00"), statement.render());
    }

    @Test
    @DisplayName("a line below the stated floor is refused when the message is built")
    void floorIsAPromise() {
        // The floor is a promise about what the message contains. A message that breaks it makes
        // the floor useless for reconciliation.
        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                () -> Mt942.builder()
                        .from("ITAUBRSP").to("CORPBRSP")
                        .account("60701190/0001/12345678")
                        .floorLimit(usd("1000.00"))
                        .on(TODAY)
                        .credit(TODAY, usd("50.00"), "NTRF", "SMALL")
                        .build());

        assertTrue(refusal.getMessage().contains("below the stated floor"), refusal.getMessage());
    }

    @Test
    @DisplayName("the message type is 942 and it carries its own repeating lines")
    void rendersAsAnInterimStatement() {
        String rendered = interim().render();

        assertTrue(rendered.contains("{2:I942CORPBRSPAXXXN}"), rendered);
        assertEquals(3, rendered.split(":61:", -1).length - 1, "one line per movement");
        assertTrue(rendered.contains(":90C:2USD28200,00"), rendered);
        assertTrue(rendered.contains(":90D:1USD12500,50"), rendered);
    }

    @Test
    @DisplayName("a quiet morning reports nothing moved rather than failing")
    void emptyInterimStatement() {
        Mt942 quiet = Mt942.builder()
                .from("ITAUBRSP").to("CORPBRSP")
                .account("60701190/0001/12345678")
                .floorLimit(usd("1000.00"))
                .on(TODAY)
                .build();

        assertEquals(0, quiet.credits().count());
        assertEquals(Money.zero(Currencies.USD), quiet.netMovement());
        assertTrue(quiet.render().contains(":90C:0USD0,00"), quiet.render());
    }

    @Test
    @DisplayName("the net movement is not a balance and must not be added to yesterday's")
    void netMovementIsNotABalance() {
        // Adding it to yesterday's closing balance gives a figure that omits everything below the
        // floor limit.
        Mt942 statement = interim();

        assertEquals(usd("15699.50"), statement.netMovement());
        assertFalse(statement.hasClosingBalance(),
                "the message cannot produce a balance and says so");
    }
}
