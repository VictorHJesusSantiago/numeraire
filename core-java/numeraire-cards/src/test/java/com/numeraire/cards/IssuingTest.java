package com.numeraire.cards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.cards.issuing.CardTransaction;
import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class IssuingTest {

    private static final Instant BOUGHT = Instant.parse("2026-03-10T19:30:00Z");

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    @Nested
    class TheThreeEvents {

        @Test
        @DisplayName("an authorisation reserves money and moves nothing")
        void authorisationMovesNothing() {
            // The cardholder's available balance falls and their ledger balance does not.
            CardTransaction transaction =
                    CardTransaction.ordinary("AUTH-001", brl("120.00"), BOUGHT);

            assertEquals(CardTransaction.State.AUTHORISED, transaction.state());
            assertEquals(brl("120.00"), transaction.heldAmount(BOUGHT));
            assertFalse(transaction.affectsLedgerBalance(), "nothing has moved");
            assertTrue(transaction.clearedAmount().isEmpty());
        }

        @Test
        @DisplayName("clearing is where the ledger moves, and it releases the hold")
        void clearingMovesTheLedger() {
            CardTransaction transaction =
                    CardTransaction.ordinary("AUTH-002", brl("120.00"), BOUGHT);
            transaction.clear(BOUGHT.plus(Duration.ofDays(1)), brl("120.00"));

            assertEquals(CardTransaction.State.CLEARED, transaction.state());
            assertTrue(transaction.affectsLedgerBalance());
            assertEquals(Money.zero(Currencies.BRL),
                    transaction.heldAmount(BOUGHT.plus(Duration.ofDays(1))),
                    "the hold goes when the ledger takes over");
        }

        @Test
        @DisplayName("settlement is the banks' cash flow and not the cardholder's balance")
        void settlementIsSeparate() {
            // The issuer keeps the interchange, so the acquirer receives less than the cardholder
            // was charged. Entirely invisible to the cardholder.
            CardTransaction transaction =
                    CardTransaction.ordinary("AUTH-003", brl("120.00"), BOUGHT);
            transaction.clear(BOUGHT.plus(Duration.ofDays(1)), brl("120.00"));
            transaction.settle(BOUGHT.plus(Duration.ofDays(2)), brl("1.80"));

            assertEquals(brl("120.00"), transaction.cardholderCharge().orElseThrow());
            assertEquals(brl("118.20"), transaction.acquirerReceives().orElseThrow());
            assertEquals(brl("1.80"), transaction.interchangeEarned().orElseThrow());
        }
    }

    @Nested
    class WhenTheAmountsDiffer {

        @Test
        @DisplayName("a fuel pump reserves a hundred and charges forty")
        void partialCapture() {
            CardTransaction fuel = CardTransaction.ordinary("AUTH-FUEL", brl("100.00"), BOUGHT);
            fuel.clear(BOUGHT.plus(Duration.ofHours(1)), brl("40.00"));

            assertTrue(fuel.isPartialCapture());
            assertEquals(brl("-60.00"), fuel.clearingDifference());
            assertEquals(brl("40.00"), fuel.cardholderCharge().orElseThrow());
        }

        @Test
        @DisplayName("a restaurant may clear above the authorisation, up to the tip tolerance")
        void tipTolerance() {
            CardTransaction dinner = CardTransaction.restaurant("AUTH-DIN", brl("100.00"), BOUGHT);
            dinner.clear(BOUGHT.plus(Duration.ofHours(2)), brl("118.00"));

            assertEquals(brl("18.00"), dinner.clearingDifference());
            assertEquals(CardTransaction.State.CLEARED, dinner.state());
        }

        @Test
        @DisplayName("above the tolerance is refused, or a coffee authorisation buys anything")
        void toleranceHasACeiling() {
            CardTransaction dinner = CardTransaction.restaurant("AUTH-DIN", brl("100.00"), BOUGHT);

            IllegalStateException refusal = assertThrows(IllegalStateException.class,
                    () -> dinner.clear(BOUGHT.plus(Duration.ofHours(2)), brl("130.00")));
            assertTrue(refusal.getMessage().contains("tip tolerance"), refusal.getMessage());
        }

        @Test
        @DisplayName("an ordinary merchant gets no tolerance at all")
        void noToleranceElsewhere() {
            CardTransaction shop = CardTransaction.ordinary("AUTH-SHOP", brl("100.00"), BOUGHT);

            assertThrows(IllegalStateException.class,
                    () -> shop.clear(BOUGHT.plus(Duration.ofHours(1)), brl("100.01")));
            shop.clear(BOUGHT.plus(Duration.ofHours(1)), brl("100.00"));
        }
    }

    @Nested
    class WhenNothingArrives {

        @Test
        @DisplayName("an unclaimed authorisation expires and the hold goes")
        void expiry() {
            // A hotel pre-authorisation that is never used. The customer's money must not be held
            // forever.
            CardTransaction hotel = CardTransaction.ordinary("AUTH-HOTEL", brl("2000.00"), BOUGHT);
            Instant later = BOUGHT.plus(Duration.ofDays(8));

            assertTrue(hotel.isExpiredAt(later));
            assertEquals(Money.zero(Currencies.BRL), hotel.heldAmount(later));

            hotel.expire(later);
            assertEquals(CardTransaction.State.EXPIRED, hotel.state());
            assertFalse(hotel.affectsLedgerBalance(), "no ledger entry was ever made");
        }

        @Test
        @DisplayName("an expired authorisation cannot be cleared")
        void expiredCannotClear() {
            CardTransaction transaction =
                    CardTransaction.ordinary("AUTH-OLD", brl("100.00"), BOUGHT);

            assertThrows(IllegalStateException.class,
                    () -> transaction.clear(BOUGHT.plus(Duration.ofDays(8)), brl("100.00")));
        }

        @Test
        @DisplayName("a reversal releases the hold and makes no ledger entry")
        void reversal() {
            CardTransaction transaction =
                    CardTransaction.ordinary("AUTH-REV", brl("100.00"), BOUGHT);
            transaction.reverse(BOUGHT.plus(Duration.ofHours(1)), "merchant cancelled");

            assertEquals(CardTransaction.State.REVERSED, transaction.state());
            assertFalse(transaction.affectsLedgerBalance());
            assertEquals(Money.zero(Currencies.BRL),
                    transaction.heldAmount(BOUGHT.plus(Duration.ofHours(2))));
        }

        @Test
        @DisplayName("expiring before the window closes is refused")
        void cannotExpireEarly() {
            CardTransaction transaction =
                    CardTransaction.ordinary("AUTH-004", brl("100.00"), BOUGHT);
            assertThrows(IllegalStateException.class,
                    () -> transaction.expire(BOUGHT.plus(Duration.ofDays(2))));
        }
    }

    @Nested
    class Ordering {

        @Test
        @DisplayName("the three events happen in order and only once each")
        void statesAreOrdered() {
            CardTransaction transaction =
                    CardTransaction.ordinary("AUTH-005", brl("100.00"), BOUGHT);

            assertThrows(IllegalStateException.class,
                    () -> transaction.settle(BOUGHT.plus(Duration.ofDays(2)), brl("1.50")));

            transaction.clear(BOUGHT.plus(Duration.ofDays(1)), brl("100.00"));
            assertThrows(IllegalStateException.class,
                    () -> transaction.clear(BOUGHT.plus(Duration.ofDays(1)), brl("100.00")));
            assertThrows(IllegalStateException.class,
                    () -> transaction.reverse(BOUGHT.plus(Duration.ofDays(1)), "too late"));

            transaction.settle(BOUGHT.plus(Duration.ofDays(2)), brl("1.50"));
            assertThrows(IllegalStateException.class,
                    () -> transaction.settle(BOUGHT.plus(Duration.ofDays(3)), brl("1.50")));
        }

        @Test
        @DisplayName("interchange cannot exceed the transaction")
        void interchangeIsBounded() {
            CardTransaction transaction =
                    CardTransaction.ordinary("AUTH-006", brl("100.00"), BOUGHT);
            transaction.clear(BOUGHT.plus(Duration.ofDays(1)), brl("100.00"));

            assertThrows(IllegalArgumentException.class,
                    () -> transaction.settle(BOUGHT.plus(Duration.ofDays(2)), brl("150.00")));
        }

        @Test
        @DisplayName("every event is recorded in order")
        void historyIsKept() {
            CardTransaction transaction =
                    CardTransaction.ordinary("AUTH-007", brl("100.00"), BOUGHT);
            transaction.clear(BOUGHT.plus(Duration.ofDays(1)), brl("95.00"));
            transaction.settle(BOUGHT.plus(Duration.ofDays(2)), brl("1.42"));

            assertEquals(3, transaction.history().size());
            assertTrue(transaction.history().get(1).contains("authorised 100.00 BRL"),
                    transaction.history().toString());
        }

        @Test
        @DisplayName("an authorisation of zero is not an authorisation")
        void refusesZero() {
            assertThrows(IllegalArgumentException.class,
                    () -> CardTransaction.ordinary("AUTH-008", Money.zero(Currencies.BRL), BOUGHT));
        }
    }
}
