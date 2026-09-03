package com.numeraire.cards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.cards.issuing.CardLifecycle;
import com.numeraire.cards.issuing.CardTransaction;
import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class LifecycleTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);
    private static final Instant NOW = Instant.parse("2026-03-10T19:30:00Z");

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static CardLifecycle card() {
        return new CardLifecycle("card-1", "acc-1",
                Pan.of("4111111111111111"), YearMonth.of(2028, 12));
    }

    @Nested
    class TheCardsLife {

        @Test
        @DisplayName("a card in the post does nothing until the cardholder says they have it")
        void activation() {
            CardLifecycle newCard = card();

            assertEquals(CardLifecycle.Status.ISSUED, newCard.status());
            assertFalse(newCard.isUsableOn(TODAY), "a card in the post may be in other hands");

            newCard.activate(TODAY);
            assertTrue(newCard.isUsableOn(TODAY));
        }

        @Test
        @DisplayName("blocking is reversible and cancelling is not")
        void blockingAndCancelling() {
            CardLifecycle active = card();
            active.activate(TODAY);
            active.block(TODAY, "cliente perdeu o cartao, procurando");

            assertFalse(active.isUsableOn(TODAY));
            active.unblock(TODAY.plusDays(1));
            assertTrue(active.isUsableOn(TODAY.plusDays(1)));

            active.cancel(TODAY.plusDays(2), "encerramento de conta");
            assertThrows(IllegalStateException.class, () -> active.unblock(TODAY.plusDays(3)));
        }

        @Test
        @DisplayName("a card is usable through the last day of its expiry month")
        void expiryIsEndOfMonth() {
            // Cutting it off a month early is a common and irritating error.
            CardLifecycle active = card();
            active.activate(TODAY);

            assertTrue(active.isUsableOn(LocalDate.of(2028, 12, 31)));
            assertFalse(active.isUsableOn(LocalDate.of(2029, 1, 1)));
            assertThrows(IllegalStateException.class,
                    () -> active.expire(LocalDate.of(2028, 12, 15)));

            active.expire(LocalDate.of(2029, 1, 1));
            assertEquals(CardLifecycle.Status.EXPIRED, active.status());
        }
    }

    @Nested
    class Replacement {

        @Test
        @DisplayName("an expiry renewal keeps the number, so recurring payments continue")
        void expiryKeepsTheNumber() {
            // Changing it breaks every recurring payment the customer has set up, for no benefit.
            CardLifecycle expiring = card();
            expiring.activate(TODAY);

            CardLifecycle.Replacement replacement = expiring.replaceWith(
                    "card-2", Pan.of("4111111111111111"), YearMonth.of(2032, 12),
                    CardLifecycle.ReplacementReason.EXPIRY, TODAY);

            assertTrue(replacement.storedCredentialsSurvive());
            assertTrue(replacement.consequence().contains("continue"));
            assertEquals(expiring.pan(), replacement.card().pan());
        }

        @Test
        @DisplayName("a compromise changes the number, and it has to")
        void compromiseChangesTheNumber() {
            // The point of replacing a compromised card is that the old number stops working.
            CardLifecycle compromised = card();
            compromised.activate(TODAY);

            CardLifecycle.Replacement replacement = compromised.replaceWith(
                    "card-2", Pan.of("4111111111111129"), YearMonth.of(2032, 12),
                    CardLifecycle.ReplacementReason.THEFT, TODAY);

            assertFalse(replacement.storedCredentialsSurvive());
            assertTrue(replacement.consequence().contains("one at\n a time".replace("\n ", " "))
                            || replacement.consequence().contains("one at a time"),
                    replacement.consequence());
            assertEquals(CardLifecycle.Status.REPLACED, compromised.status());
            assertEquals("card-2", compromised.replacedBy().orElseThrow());
            assertEquals("card-1", replacement.card().replaces().orElseThrow());
        }

        @Test
        @DisplayName("reusing the number on a compromise is refused")
        void compromiseCannotReuseTheNumber() {
            CardLifecycle compromised = card();
            compromised.activate(TODAY);

            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> compromised.replaceWith("card-2", Pan.of("4111111111111111"),
                            YearMonth.of(2032, 12),
                            CardLifecycle.ReplacementReason.COMPROMISE, TODAY));

            assertTrue(refusal.getMessage().contains("compromised credential working"),
                    refusal.getMessage());
        }

        @Test
        @DisplayName("changing the number on a renewal is refused too")
        void renewalCannotChangeTheNumber() {
            CardLifecycle expiring = card();
            expiring.activate(TODAY);

            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> expiring.replaceWith("card-2", Pan.of("4111111111111129"),
                            YearMonth.of(2032, 12),
                            CardLifecycle.ReplacementReason.EXPIRY, TODAY));

            assertTrue(refusal.getMessage().contains("for no benefit"), refusal.getMessage());
        }

        @Test
        @DisplayName("the account survives the card, which is why they are different things")
        void theAccountPersists() {
            CardLifecycle first = card();
            first.activate(TODAY);

            CardLifecycle second = first.replaceWith("card-2", Pan.of("4111111111111129"),
                    YearMonth.of(2032, 12), CardLifecycle.ReplacementReason.LOSS, TODAY).card();

            assertEquals(first.accountId(), second.accountId());
            assertFalse(first.cardId().equals(second.cardId()));
        }

        @Test
        @DisplayName("a card cannot be replaced twice")
        void replacedOnce() {
            CardLifecycle original = card();
            original.activate(TODAY);
            original.replaceWith("card-2", Pan.of("4111111111111129"), YearMonth.of(2032, 12),
                    CardLifecycle.ReplacementReason.LOSS, TODAY);

            assertThrows(IllegalStateException.class,
                    () -> original.replaceWith("card-3", Pan.of("4111111111111137"),
                            YearMonth.of(2032, 12),
                            CardLifecycle.ReplacementReason.LOSS, TODAY.plusDays(1)));
        }
    }

    @Nested
    class IncrementalAuthorisation {

        @Test
        @DisplayName("raising an authorisation reserves the new total, not the total twice")
        void incrementRaisesTheSameReservation() {
            // A second authorisation reduces the guest's available balance twice, and the first
            // only releases when it expires a week later. The guest is short of money they never
            // spent.
            CardTransaction stay = CardTransaction.ordinary("AUTH-HOTEL", brl("800.00"), NOW);
            stay.increment(NOW.plus(Duration.ofDays(2)), brl("1400.00"));

            assertEquals(brl("1400.00"), stay.heldAmount(NOW.plus(Duration.ofDays(2))),
                    "one reservation, at the new total");
            assertEquals(brl("600.00"), stay.incrementedBy());
            assertTrue(stay.wasIncremented());
        }

        @Test
        @DisplayName("lowering an authorisation is not an increment")
        void loweringIsADifferentOperation() {
            // It is a partial reversal, which releases the difference and is a different message
            // with different accounting.
            CardTransaction stay = CardTransaction.ordinary("AUTH-HOTEL", brl("800.00"), NOW);

            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> stay.increment(NOW.plus(Duration.ofDays(1)), brl("500.00")));
            assertTrue(refusal.getMessage().contains("partial reversal"), refusal.getMessage());
        }

        @Test
        @DisplayName("the clearing tolerance follows the raised amount")
        void clearingFollowsTheIncrement() {
            CardTransaction stay = CardTransaction.ordinary("AUTH-HOTEL", brl("800.00"), NOW);
            stay.increment(NOW.plus(Duration.ofDays(2)), brl("1400.00"));

            stay.clear(NOW.plus(Duration.ofDays(3)), brl("1400.00"));
            assertEquals(brl("1400.00"), stay.cardholderCharge().orElseThrow());
        }

        @Test
        @DisplayName("an expired authorisation cannot be raised")
        void cannotIncrementAnExpiredAuthorisation() {
            CardTransaction stay = CardTransaction.ordinary("AUTH-HOTEL", brl("800.00"), NOW);

            assertThrows(IllegalStateException.class,
                    () -> stay.increment(NOW.plus(Duration.ofDays(8)), brl("1400.00")));
        }

        @Test
        @DisplayName("an unincremented authorisation reports no increment")
        void noIncrement() {
            CardTransaction plain = CardTransaction.ordinary("AUTH-1", brl("120.00"), NOW);

            assertFalse(plain.wasIncremented());
            assertEquals(Money.zero(Currencies.BRL), plain.incrementedBy());
        }
    }
}
