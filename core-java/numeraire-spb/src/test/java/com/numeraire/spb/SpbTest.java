package com.numeraire.spb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SpbTest {

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    @Nested
    class TedWindows {

        private final SettlementWindow str = SettlementWindow.str(2025, 2027);

        @Test
        @DisplayName("inside the window a TED settles the same day")
        void sameDaySettlement() {
            LocalDateTime tuesday = LocalDateTime.of(2026, 3, 10, 14, 0);

            assertTrue(str.settlesSameDay(tuesday));
            assertEquals(LocalDate.of(2026, 3, 10), str.settlementDate(tuesday));
            assertEquals(Duration.ZERO, str.delayFor(tuesday));
        }

        @Test
        @DisplayName("five minutes after the close it settles the next business day")
        void afterTheCutOff() {
            // The complaint every Brazilian bank receives. Nothing failed: the STR was closed.
            LocalDateTime justAfter = LocalDateTime.of(2026, 3, 10, 17, 5);

            assertFalse(str.settlesSameDay(justAfter));
            assertEquals(LocalDate.of(2026, 3, 11), str.settlementDate(justAfter));
        }

        @Test
        @DisplayName("the Friday before Carnival settles on the Wednesday")
        void carnivalIsTheWorstCase() {
            // Carnival 2026: Easter is 5 April, so Carnival Monday and Tuesday are 16 and 17
            // February. A TED sent at 17:05 on Friday the 13th arrives on Wednesday the 18th.
            LocalDateTime fridayEvening = LocalDateTime.of(2026, 2, 13, 17, 5);

            assertEquals(LocalDate.of(2026, 2, 18), str.settlementDate(fridayEvening));
            assertTrue(str.delayFor(fridayEvening).toDays() >= 4);
        }

        @Test
        @DisplayName("before the window opens it still settles today, waiting for the system")
        void earlyMorningStillSettlesToday() {
            // The payment waits for the system to open rather than for the next day.
            LocalDateTime earlyTuesday = LocalDateTime.of(2026, 3, 10, 5, 0);

            assertFalse(str.isOpenAt(earlyTuesday));
            assertEquals(LocalDate.of(2026, 3, 10), str.settlementDate(earlyTuesday));
            assertEquals(LocalDateTime.of(2026, 3, 10, 6, 30), str.nextOpening(earlyTuesday));
            assertEquals(90, str.delayFor(earlyTuesday).toMinutes());
        }

        @Test
        @DisplayName("a weekend submission settles on the Monday")
        void weekends() {
            LocalDateTime saturday = LocalDateTime.of(2026, 3, 14, 10, 0);

            assertFalse(str.settlesSameDay(saturday));
            assertEquals(LocalDate.of(2026, 3, 16), str.settlementDate(saturday));
        }

        @Test
        @DisplayName("a bank's own cut-off is earlier than the system's")
        void bankCutOffsAreEarlier() {
            // The gap is processing time, and a payment accepted at 16:59 that misses the STR is
            // the bank's problem rather than the customer's.
            SettlementWindow bank = str.withCutOff(LocalTime.of(16, 30));
            LocalDateTime quarterToFive = LocalDateTime.of(2026, 3, 10, 16, 45);

            assertTrue(str.settlesSameDay(quarterToFive), "the STR is still open");
            assertFalse(bank.settlesSameDay(quarterToFive), "the bank has stopped accepting");
            assertEquals(LocalDate.of(2026, 3, 11), bank.settlementDate(quarterToFive));
        }

        @Test
        @DisplayName("a cut-off later than the system's close is refused")
        void cutOffMustBeEarlier() {
            assertThrows(IllegalArgumentException.class,
                    () -> str.withCutOff(LocalTime.of(18, 0)));
        }
    }

    @Nested
    class TheSpecialReturn {

        private static final Instant SENT = Instant.parse("2026-03-10T14:32:00Z");

        private SpecialReturn claim() {
            return new SpecialReturn("E2E-0001", brl("5000.00"), SENT,
                    SpecialReturn.Ground.FRAUD);
        }

        @Test
        @DisplayName("the funds are blocked before anyone decides anything")
        void blockingIsImmediate() {
            // A scam moves money through three accounts in twenty minutes. A mechanism that
            // deliberates first recovers nothing.
            SpecialReturn claim = claim();
            claim.open(SENT.plus(Duration.ofHours(2)), brl("5000.00"));

            assertEquals(SpecialReturn.Status.OPEN, claim.status());
            assertEquals(brl("5000.00"), claim.blockedAmount().orElseThrow());
        }

        @Test
        @DisplayName("partial recovery is the normal outcome, not the exception")
        void partialRecovery() {
            // The money has usually been partly spent by the time the claim is opened. The
            // mechanism returns what is left rather than making the receiving institution good for
            // the difference.
            SpecialReturn claim = claim();
            claim.open(SENT.plus(Duration.ofHours(6)), brl("1800.00"));
            claim.accept(SENT.plus(Duration.ofDays(2)), "fraude confirmada");

            assertEquals(brl("1800.00"), claim.returnedAmount());
            assertEquals(brl("3200.00"), claim.unrecovered());
            assertTrue(claim.isPartialRecovery());
            assertFalse(claim.isFullRecovery());
        }

        @Test
        @DisplayName("nothing left means nothing comes back")
        void nothingLeft() {
            SpecialReturn claim = claim();
            claim.open(SENT.plus(Duration.ofDays(3)), Money.zero(Currencies.BRL));
            claim.accept(SENT.plus(Duration.ofDays(4)), "fraude confirmada, sem saldo");

            assertEquals(Money.zero(Currencies.BRL), claim.returnedAmount());
            assertEquals(brl("5000.00"), claim.unrecovered());
        }

        @Test
        @DisplayName("more in the account than was sent still returns only what was sent")
        void neverReturnsMoreThanWasSent() {
            SpecialReturn claim = claim();
            claim.open(SENT.plus(Duration.ofHours(1)), brl("50000.00"));

            assertEquals(brl("5000.00"), claim.blockedAmount().orElseThrow());
        }

        @Test
        @DisplayName("the claim window is eighty days and not a day more")
        void claimWindow() {
            SpecialReturn claim = claim();
            assertEquals(SENT.plus(Duration.ofDays(80)), claim.claimDeadline());

            SpecialReturn late = claim();
            IllegalStateException refusal = assertThrows(IllegalStateException.class,
                    () -> late.open(SENT.plus(Duration.ofDays(81)), brl("5000.00")));
            assertTrue(refusal.getMessage().contains("80 days"), refusal.getMessage());

            claim().open(SENT.plus(Duration.ofDays(80)), brl("5000.00"));
        }

        @Test
        @DisplayName("the receiving institution has seven days to decide")
        void analysisWindow() {
            SpecialReturn claim = claim();
            Instant opened = SENT.plus(Duration.ofDays(1));
            claim.open(opened, brl("5000.00"));

            assertEquals(opened.plus(Duration.ofDays(7)), claim.analysisDeadline().orElseThrow());
            assertFalse(claim.isAnalysisOverdue(opened.plus(Duration.ofDays(7))));
            assertTrue(claim.isAnalysisOverdue(opened.plus(Duration.ofDays(8))));

            assertThrows(IllegalStateException.class,
                    () -> claim.accept(opened.plus(Duration.ofDays(8)), "late"));
        }

        @Test
        @DisplayName("an undecided claim expires and returns nothing")
        void expiry() {
            SpecialReturn claim = claim();
            Instant opened = SENT.plus(Duration.ofDays(1));
            claim.open(opened, brl("5000.00"));

            assertThrows(IllegalStateException.class,
                    () -> claim.expire(opened.plus(Duration.ofDays(3))));

            claim.expire(opened.plus(Duration.ofDays(8)));
            assertEquals(SpecialReturn.Status.EXPIRED, claim.status());
            assertEquals(Money.zero(Currencies.BRL), claim.returnedAmount());
        }

        @Test
        @DisplayName("a refusal returns nothing and closes the claim")
        void refusal() {
            SpecialReturn claim = claim();
            claim.open(SENT.plus(Duration.ofDays(1)), brl("5000.00"));
            claim.refuse(SENT.plus(Duration.ofDays(3)), "transacao legitima, sem indicio de fraude");

            assertEquals(SpecialReturn.Status.REFUSED, claim.status());
            assertEquals(Money.zero(Currencies.BRL), claim.returnedAmount());
            assertTrue(claim.decision().orElseThrow().contains("legitima"));
        }

        @Test
        @DisplayName("a claim cannot be opened or decided twice")
        void statesAreTerminal() {
            SpecialReturn claim = claim();
            claim.open(SENT.plus(Duration.ofDays(1)), brl("5000.00"));

            assertThrows(IllegalStateException.class,
                    () -> claim.open(SENT.plus(Duration.ofDays(2)), brl("5000.00")));

            claim.accept(SENT.plus(Duration.ofDays(2)), "fraude");
            assertThrows(IllegalStateException.class,
                    () -> claim.refuse(SENT.plus(Duration.ofDays(3)), "changed my mind"));
        }

        @Test
        @DisplayName("the two grounds are fraud and operational failure, and nothing else")
        void groundsAreNarrow() {
            // A general right to reverse would destroy the finality Pix is built on. "The goods
            // never arrived" is a commercial dispute, not a MED.
            assertEquals(2, SpecialReturn.Ground.values().length);
            assertTrue(SpecialReturn.Ground.FRAUD.description().contains("fraude"));
            assertTrue(SpecialReturn.Ground.OPERATIONAL_FAILURE.description()
                    .contains("falha operacional"));
        }

        @Test
        @DisplayName("a claim cannot precede its own transaction")
        void noTimeTravel() {
            SpecialReturn claim = claim();
            assertThrows(IllegalStateException.class,
                    () -> claim.open(SENT.minus(Duration.ofDays(1)), brl("5000.00")));
        }
    }
}
