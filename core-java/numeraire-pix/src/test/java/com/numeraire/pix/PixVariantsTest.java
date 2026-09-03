package com.numeraire.pix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.common.time.BusinessCalendar;
import com.numeraire.pix.schedule.ScheduledPix;
import com.numeraire.pix.withdrawal.PixWithdrawal;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class PixVariantsTest {

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static final BusinessCalendar BRAZIL = BusinessCalendar.brazil(2025, 2027);

    @Nested
    class SaqueAndTroco {

        @Test
        @DisplayName("the night limit is a fifth of the day limit, because the risk is coercion")
        void nightLimit() {
            // Someone forced to withdraw at a shop at midnight is the scenario, and the limit is
            // set low enough that the loss is bounded.
            PixWithdrawal day = PixWithdrawal.saque(
                    brl("400.00"), LocalTime.of(14, 0), "60701190", true);
            PixWithdrawal night = PixWithdrawal.saque(
                    brl("400.00"), LocalTime.of(23, 0), "60701190", true);

            assertTrue(day.isDaytime());
            assertEquals(brl("500.00"), day.limit());
            assertTrue(day.authorise().allowed());

            assertFalse(night.isDaytime());
            assertEquals(brl("100.00"), night.limit());
            assertTrue(night.authorise().isRefused());
            assertEquals("ABOVE_LIMIT", night.authorise().code());
        }

        @Test
        @DisplayName("the window is the customer's local time")
        void windowBoundaries() {
            // Applying the day limit at 21:00 because the server is in another timezone hands an
            // attacker five times the amount.
            assertTrue(PixWithdrawal.saque(brl("10.00"), LocalTime.of(6, 0), "1", true).isDaytime());
            assertTrue(PixWithdrawal.saque(brl("10.00"), LocalTime.of(19, 59), "1", true)
                    .isDaytime());
            assertFalse(PixWithdrawal.saque(brl("10.00"), LocalTime.of(20, 0), "1", true)
                    .isDaytime());
            assertFalse(PixWithdrawal.saque(brl("10.00"), LocalTime.of(5, 59), "1", true)
                    .isDaytime());
        }

        @Test
        @DisplayName("Troco debits the cash and the purchase, and Saque only the cash")
        void whatIsDebited() {
            PixWithdrawal troco = PixWithdrawal.troco(
                    brl("100.00"), brl("38.50"), LocalTime.of(14, 0), "60701190", true);

            assertEquals(brl("138.50"), troco.totalDebited());
            assertEquals(brl("100.00"),
                    PixWithdrawal.saque(brl("100.00"), LocalTime.of(14, 0), "1", true)
                            .totalDebited());
        }

        @Test
        @DisplayName("Troco without a purchase is a Saque, and calling it Troco misreports it")
        void thetwoAreNotInterchangeable() {
            assertThrows(IllegalArgumentException.class, () -> new PixWithdrawal(
                    PixWithdrawal.Kind.TROCO, brl("100.00"), null, LocalTime.of(14, 0), "1", true));

            assertThrows(IllegalArgumentException.class, () -> new PixWithdrawal(
                    PixWithdrawal.Kind.SAQUE, brl("100.00"), brl("38.50"),
                    LocalTime.of(14, 0), "1", true));
        }

        @Test
        @DisplayName("an unregistered agent has nobody to settle with")
        void agentMustBeRegistered() {
            PixWithdrawal withdrawal = PixWithdrawal.saque(
                    brl("50.00"), LocalTime.of(14, 0), "99999999", false);

            assertTrue(withdrawal.authorise().isRefused());
            assertEquals("AGENT_NOT_REGISTERED", withdrawal.authorise().code());
        }

        @Test
        @DisplayName("the agent is paid, which is why the network of cash points exists")
        void agentIsPaid() {
            // The shop is paid for cash it would otherwise have collected, so cash points appear
            // where no bank would put a machine.
            PixWithdrawal withdrawal = PixWithdrawal.saque(
                    brl("200.00"), LocalTime.of(14, 0), "60701190", true);

            assertEquals(brl("1.50"), withdrawal.agentFee(brl("1.50")));
        }
    }

    @Nested
    class Scheduling {

        private ScheduledPix schedule(LocalDate first, ScheduledPix.Recurrence recurrence) {
            return new ScheduledPix("sch-1", brl("1200.00"), first, recurrence,
                    brl("2000.00"), BRAZIL);
        }

        @Test
        @DisplayName("the balance is checked at execution, not at scheduling")
        void balanceIsCheckedLate() {
            // Reserving at schedule time takes money from a customer who has not paid anything yet,
            // for a week.
            ScheduledPix scheduled = schedule(LocalDate.of(2026, 3, 10),
                    ScheduledPix.Recurrence.ONCE);

            ScheduledPix.Attempt failed = scheduled.execute(
                    LocalDate.of(2026, 3, 10), brl("500.00"));

            assertFalse(failed.succeeded());
            assertTrue(failed.reason().contains("saldo insuficiente"));
            assertEquals(ScheduledPix.Status.SCHEDULED, scheduled.status(), "it retries");
        }

        @Test
        @DisplayName("a failure is retried three times and then given up on")
        void retries() {
            ScheduledPix scheduled = schedule(LocalDate.of(2026, 3, 10),
                    ScheduledPix.Recurrence.ONCE);

            scheduled.execute(LocalDate.of(2026, 3, 10), brl("0.00"));
            assertTrue(scheduled.nextAttempt(LocalDate.of(2026, 3, 10)).isPresent());

            scheduled.execute(LocalDate.of(2026, 3, 11), brl("0.00"));
            scheduled.execute(LocalDate.of(2026, 3, 12), brl("0.00"));

            assertEquals(ScheduledPix.Status.FAILED, scheduled.status());
            assertTrue(scheduled.nextAttempt(LocalDate.of(2026, 3, 12)).isEmpty());
            assertEquals(3, scheduled.attempts().size());
        }

        @Test
        @DisplayName("a retry lands on a business day, because nothing settles on a Sunday")
        void retriesSkipNonBusinessDays() {
            ScheduledPix scheduled = schedule(LocalDate.of(2026, 3, 13),
                    ScheduledPix.Recurrence.ONCE);
            scheduled.execute(LocalDate.of(2026, 3, 13), brl("0.00"));

            // Friday the 13th fails; the next attempt is Monday the 16th.
            assertEquals(LocalDate.of(2026, 3, 16),
                    scheduled.nextAttempt(LocalDate.of(2026, 3, 13)).orElseThrow());
        }

        @Test
        @DisplayName("a payment scheduled for a Saturday runs on the Monday, not the Friday")
        void movesForward() {
            // Running it on the Friday takes the money before the customer has it.
            ScheduledPix scheduled = schedule(LocalDate.of(2026, 3, 14),
                    ScheduledPix.Recurrence.ONCE);

            assertEquals(LocalDate.of(2026, 3, 16),
                    scheduled.effectiveExecutionDate(LocalDate.of(2026, 3, 14)));
        }

        @Test
        @DisplayName("the customer is warned the business day before")
        void noticeBeforeExecution() {
            // A notification the evening before is what lets them move money across, and it is the
            // single thing that most reduces failure.
            ScheduledPix scheduled = schedule(LocalDate.of(2026, 3, 16),
                    ScheduledPix.Recurrence.ONCE);

            assertEquals(LocalDate.of(2026, 3, 13), scheduled.noticeDate(), "the Friday before");
        }

        @Test
        @DisplayName("a successful one-off completes and a recurring one continues")
        void completion() {
            ScheduledPix once = schedule(LocalDate.of(2026, 3, 10),
                    ScheduledPix.Recurrence.ONCE);
            once.execute(LocalDate.of(2026, 3, 10), brl("5000.00"));
            assertEquals(ScheduledPix.Status.COMPLETED, once.status());
            assertTrue(once.nextExecution(LocalDate.of(2026, 3, 10)).isEmpty());

            ScheduledPix monthly = schedule(LocalDate.of(2026, 3, 10),
                    ScheduledPix.Recurrence.MONTHLY);
            monthly.execute(LocalDate.of(2026, 3, 10), brl("5000.00"));
            assertEquals(ScheduledPix.Status.SCHEDULED, monthly.status());
            assertEquals(LocalDate.of(2026, 4, 10),
                    monthly.nextExecution(LocalDate.of(2026, 3, 10)).orElseThrow());
        }

        @Test
        @DisplayName("the customer can cancel before the next execution")
        void cancellation() {
            ScheduledPix monthly = schedule(LocalDate.of(2026, 3, 10),
                    ScheduledPix.Recurrence.MONTHLY);
            monthly.cancel();

            assertEquals(ScheduledPix.Status.CANCELLED, monthly.status());
            assertThrows(IllegalStateException.class,
                    () -> monthly.execute(LocalDate.of(2026, 4, 10), brl("5000.00")));
        }
    }

    @Nested
    class Automatico {

        @Test
        @DisplayName("a collection above the payer's own limit never moves money")
        void limitIsUpstream() {
            // The same protection Brazilian direct debit has: the authorisation lives at the
            // payer's bank, so an unauthorised collection is refused rather than reversed.
            ScheduledPix authorisation = new ScheduledPix("auto-1", brl("200.00"),
                    LocalDate.of(2026, 3, 10), ScheduledPix.Recurrence.MONTHLY,
                    brl("300.00"), BRAZIL);

            assertTrue(authorisation.honoursCollection(brl("250.00")));
            assertFalse(authorisation.honoursCollection(brl("400.00")));
        }

        @Test
        @DisplayName("a cancelled authorisation honours nothing")
        void cancellationStopsCollections() {
            ScheduledPix authorisation = new ScheduledPix("auto-1", brl("200.00"),
                    LocalDate.of(2026, 3, 10), ScheduledPix.Recurrence.MONTHLY,
                    brl("300.00"), BRAZIL);
            authorisation.cancel();

            assertFalse(authorisation.honoursCollection(brl("100.00")));
        }

        @Test
        @DisplayName("an amount above its own limit cannot be scheduled at all")
        void limitIsCheckedAtSetup() {
            assertThrows(IllegalArgumentException.class, () -> new ScheduledPix(
                    "auto-1", brl("500.00"), LocalDate.of(2026, 3, 10),
                    ScheduledPix.Recurrence.MONTHLY, brl("300.00"), BRAZIL));
        }
    }
}
