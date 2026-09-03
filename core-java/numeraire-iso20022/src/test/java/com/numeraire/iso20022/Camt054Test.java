package com.numeraire.iso20022;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class Camt054Test {

    private static final Instant NOW = Instant.parse("2026-03-10T11:15:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private static Money eur(String amount) {
        return Money.of(amount, Currencies.EUR);
    }

    private static Camt054 notification() {
        return Camt054.builder()
                .messageId("NTFN-001").createdAt(NOW)
                .notificationId("2026-069-1")
                .account("DE89370400440532013000", Currencies.EUR)
                .credit("REF-A", eur("12500.00"), TODAY, TODAY, "NTRF", "PAGAMENTO CLIENTE")
                .credit("REF-B", eur("3200.00"), TODAY, TODAY, "NTRF", null)
                .build();
    }

    @Test
    @DisplayName("a notification carries no balances and says so")
    void carriesNoBalances() {
        // A system that builds a balance by accumulating notifications drifts from the real one,
        // and the drift is invisible until the statement arrives and disagrees.
        Camt054 notification = notification();

        assertFalse(notification.carriesBalances());
        assertFalse(notification.render().contains("<Bal>"), notification.render());
        assertFalse(notification.render().contains("CLBD"));
    }

    @Test
    @DisplayName("it reports what moved, and only what the customer subscribed to")
    void reportsMovements() {
        // A bank notifies what the customer asked about -- typically incoming payments above a
        // threshold, and not fees, interest or anything the customer initiated.
        Camt054 notification = notification();

        assertEquals(2, notification.entries().size());
        assertEquals(2, notification.credits().size());
        assertEquals(eur("15700.00"), notification.totalCredits());
        assertEquals(Money.zero(Currencies.EUR), notification.totalDebits());
    }

    @Test
    @DisplayName("it round-trips through XML")
    void roundTrips() {
        Camt054 original = notification();
        Camt054 parsed = Camt054.parse(original.render());

        assertEquals(original.messageId(), parsed.messageId());
        assertEquals(original.notificationId(), parsed.notificationId());
        assertEquals("DE89370400440532013000", parsed.accountIdentification());
        assertEquals(2, parsed.entries().size());
        assertEquals(eur("12500.00"), parsed.entries().get(0).amount());
        assertEquals("PAGAMENTO CLIENTE", parsed.entries().get(0).additionalInformation());
    }

    @Test
    @DisplayName("a notification with nothing in it notifies nothing")
    void refusesAnEmptyNotification() {
        assertThrows(IllegalArgumentException.class, () -> Camt054.builder()
                .account("DE89370400440532013000", Currencies.EUR)
                .build());
    }

    @Test
    @DisplayName("an amount without its currency attribute is refused, as everywhere else")
    void requiresTheCurrency() {
        String stripped = notification().render()
                .replace("<Amt Ccy=\"EUR\">", "<Amt>");

        IllegalArgumentException refusal =
                assertThrows(IllegalArgumentException.class, () -> Camt054.parse(stripped));
        assertTrue(refusal.getMessage().contains("not money"), refusal.getMessage());
    }

    @Test
    @DisplayName("a document of another type is not a camt.054")
    void refusesOtherMessages() {
        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                () -> Camt054.parse("<Document><BkToCstmrStmt/></Document>"));
        assertTrue(refusal.getMessage().contains("not a camt.054"), refusal.getMessage());
    }

    @Test
    @DisplayName("the statement is where a balance comes from, and it does add up")
    void theStatementIsTheAuthority() {
        // The pair: the notification says something arrived, the statement says what the account
        // holds, and only the second is reconcilable.
        Camt053 statement = Camt053.builder()
                .messageId("CAMT053-1").createdAt(NOW)
                .account("DE89370400440532013000")
                .opening(eur("50000.00"), TODAY.minusDays(1))
                .credit("REF-A", eur("12500.00"), TODAY, TODAY, "NTRF", null)
                .credit("REF-B", eur("3200.00"), TODAY, TODAY, "NTRF", null)
                .build();

        assertEquals(eur("65700.00"), statement.closingBalance());
        assertEquals(notification().totalCredits(), statement.totalCredits(),
                "the same movements, reported twice for different purposes");
    }
}
