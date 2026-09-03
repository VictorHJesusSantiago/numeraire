package com.numeraire.lending;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class LendingTest {

    private static final LocalDate FIRST_DUE = LocalDate.of(2026, 4, 10);

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    @Nested
    class Rates {

        @Test
        @DisplayName("twelve percent a year is not one percent a month")
        void annualToMonthlyIsARoot() {
            // The arithmetic the CET disclosure exists to expose. The twelfth root of 1.12 is
            // 1.009489, so the monthly rate is 0.9489 percent and not 1 percent.
            InterestRate annual = InterestRate.percent("12", InterestRate.Period.YEARLY);
            InterestRate monthly = annual.per(InterestRate.Period.MONTHLY);

            assertEquals(0, monthly.asPercentage().setScale(4, java.math.RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("0.9489")), "got " + monthly.asPercentage());
        }

        @Test
        @DisplayName("one percent a month compounds to 12.6825 percent a year")
        void monthlyToAnnualIsAPower() {
            InterestRate monthly = InterestRate.percent("1", InterestRate.Period.MONTHLY);
            InterestRate annual = monthly.per(InterestRate.Period.YEARLY);

            assertEquals(0, annual.asPercentage().setScale(4, java.math.RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("12.6825")), "got " + annual.asPercentage());
        }

        @Test
        @DisplayName("converting there and back returns the original rate")
        void conversionRoundTrips() {
            for (int basisPoints = 1; basisPoints <= 500; basisPoints++) {
                InterestRate monthly = InterestRate.fraction(
                        BigDecimal.valueOf(basisPoints, 4), InterestRate.Period.MONTHLY);
                InterestRate back = monthly
                        .per(InterestRate.Period.YEARLY)
                        .per(InterestRate.Period.MONTHLY);

                assertTrue(back.rate().subtract(monthly.rate()).abs()
                                .compareTo(new BigDecimal("1E-18")) < 0,
                        "round trip lost precision at " + basisPoints + " basis points");
            }
        }

        @Test
        @DisplayName("a nominal rate divides where an effective rate takes a root")
        void nominalIsNotEffective() {
            // Twelve percent a year nominal charged monthly is one percent a month, and that
            // compounds back to 12.68 percent. The quoted number and the paid number differ.
            InterestRate nominal = InterestRate.nominal("12", InterestRate.Period.YEARLY);
            InterestRate monthly = nominal.per(InterestRate.Period.MONTHLY);

            assertEquals(0, monthly.asPercentage().setScale(4, java.math.RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("1.0000")), "got " + monthly.asPercentage());
            // The effective equivalent needs the compounding frequency stated, so it is reached by
            // converting to the period it is charged in and compounding that up. Asking a nominal
            // rate for its effective annual value directly is refused, because the answer depends
            // on a frequency the rate does not carry.
            assertEquals(0, monthly.per(InterestRate.Period.YEARLY).asPercentage()
                    .setScale(4, java.math.RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("12.6825")));
            assertThrows(IllegalStateException.class, nominal::effectiveAnnual);
        }
    }

    @Nested
    class Price {

        @Test
        @DisplayName("the instalment is constant and the closing balance is exactly zero")
        void instalmentsAreConstant() {
            AmortizationSchedule schedule = AmortizationSchedule.price(
                    brl("10000.00"), InterestRate.percent("2", InterestRate.Period.MONTHLY),
                    12, FIRST_DUE);

            Money first = schedule.instalment(1).payment();
            for (int number = 1; number < 12; number++) {
                assertEquals(first, schedule.instalment(number).payment(),
                        "instalment " + number + " differs from the first");
            }
            assertEquals(Money.zero(Currencies.BRL), schedule.balanceAfter(12));
            assertEquals(brl("10000.00"), schedule.totalPrincipal());
        }

        @Test
        @DisplayName("the textbook figure comes out")
        void matchesTheTextbookPayment() {
            // 10,000 at 2 percent a month over 12: P * i(1+i)^n / ((1+i)^n - 1) = 945.60.
            // Worked by hand from the closed form, which is the only external check available for
            // an amortisation table.
            AmortizationSchedule schedule = AmortizationSchedule.price(
                    brl("10000.00"), InterestRate.percent("2", InterestRate.Period.MONTHLY),
                    12, FIRST_DUE);

            assertEquals(brl("945.60"), schedule.instalment(1).payment());
            assertEquals(brl("200.00"), schedule.instalment(1).interest(),
                    "the first month's interest is 2 percent of the whole balance");
            assertEquals(brl("745.60"), schedule.instalment(1).principal());
        }

        @Test
        @DisplayName("interest falls and principal rises across the schedule")
        void theSplitMoves() {
            AmortizationSchedule schedule = AmortizationSchedule.price(
                    brl("300000.00"), InterestRate.percent("0.9", InterestRate.Period.MONTHLY),
                    360, FIRST_DUE);

            assertTrue(schedule.instalment(1).interest()
                    .isGreaterThan(schedule.instalment(1).principal()),
                    "the first payment on a mortgage is mostly interest");
            assertTrue(schedule.instalment(360).principal()
                    .isGreaterThan(schedule.instalment(360).interest()),
                    "the last is almost entirely principal");

            for (int number = 2; number <= 360; number++) {
                assertTrue(schedule.instalment(number).interest()
                        .isLessThanOrEqual(schedule.instalment(number - 1).interest()),
                        "interest rose at instalment " + number);
            }
        }

        @Test
        @DisplayName("a zero-rate loan is just the principal split evenly")
        void handlesAZeroRate() {
            AmortizationSchedule schedule = AmortizationSchedule.price(
                    brl("1200.00"), InterestRate.percent("0", InterestRate.Period.MONTHLY),
                    12, FIRST_DUE);

            assertEquals(brl("100.00"), schedule.instalment(1).payment());
            assertEquals(Money.zero(Currencies.BRL), schedule.totalInterest());
        }
    }

    @Nested
    class Sac {

        @Test
        @DisplayName("the principal repaid is constant and the payment falls")
        void principalIsConstant() {
            AmortizationSchedule schedule = AmortizationSchedule.sac(
                    brl("12000.00"), InterestRate.percent("1", InterestRate.Period.MONTHLY),
                    12, FIRST_DUE);

            assertEquals(brl("1000.00"), schedule.instalment(1).principal());
            assertEquals(brl("1000.00"), schedule.instalment(6).principal());
            assertTrue(schedule.instalment(1).payment()
                    .isGreaterThan(schedule.instalment(12).payment()));
            assertEquals(Money.zero(Currencies.BRL), schedule.balanceAfter(12));
        }

        @Test
        @DisplayName("SAC costs less interest than Price on the same loan")
        void sacCostsLess() {
            // Principal comes down faster, so there is less balance to charge interest on. The
            // trade is that the first instalment is larger, and affordability is assessed on it.
            Money principal = brl("300000.00");
            InterestRate rate = InterestRate.percent("0.9", InterestRate.Period.MONTHLY);

            AmortizationSchedule price = AmortizationSchedule.price(principal, rate, 360, FIRST_DUE);
            AmortizationSchedule sac = AmortizationSchedule.sac(principal, rate, 360, FIRST_DUE);

            assertTrue(sac.totalInterest().isLessThan(price.totalInterest()));
            assertTrue(sac.instalment(1).payment().isGreaterThan(price.instalment(1).payment()),
                    "and the first payment is higher, which is why it is harder to qualify for");
        }
    }

    @Nested
    class TheRoundingInvariant {

        @Test
        @DisplayName("no schedule of any size at any rate leaves a residue")
        void closesAtExactlyZero() {
            // The property that matters. Rounding each instalment to the centavo accumulates error
            // across hundreds of payments, and without the final adjustment the loan never quite
            // pays off -- a lien that cannot be released over seven centavos.
            Random random = new Random(20260310L);

            for (int trial = 0; trial < 3_000; trial++) {
                Money principal = Money.ofMinor(
                        100 + random.nextLong(50_000_000L), Currencies.BRL);
                InterestRate rate = InterestRate.fraction(
                        BigDecimal.valueOf(random.nextInt(500), 4), InterestRate.Period.MONTHLY);
                int count = 1 + random.nextInt(420);
                AmortizationSchedule.System system = random.nextBoolean()
                        ? AmortizationSchedule.System.PRICE
                        : AmortizationSchedule.System.SAC;

                AmortizationSchedule schedule = system == AmortizationSchedule.System.PRICE
                        ? AmortizationSchedule.price(principal, rate, count, FIRST_DUE)
                        : AmortizationSchedule.sac(principal, rate, count, FIRST_DUE);

                // The schedule can be shorter than requested when rounding closes the loan early,
                // so the invariant is stated over the schedule that exists rather than the one that
                // was asked for.
                assertEquals(Money.zero(Currencies.BRL), schedule.balanceAfter(schedule.count()),
                        system + " left a residue on " + principal + " at " + rate
                                + " over " + count);
                assertTrue(schedule.count() <= count);
                assertEquals(principal, schedule.totalPrincipal(),
                        "the principal portions must total the amount lent");
                assertEquals(schedule.totalPaid(),
                        schedule.totalPrincipal().plus(schedule.totalInterest()));
            }
        }

        @Test
        @DisplayName("every line adds up on its own")
        void everyLineBalances() {
            // Instalment's constructor enforces this, so building a long schedule at an awkward
            // rate is the test: if any line did not add up, construction would have thrown.
            AmortizationSchedule schedule = AmortizationSchedule.price(
                    brl("77777.77"), InterestRate.percent("1.37", InterestRate.Period.MONTHLY),
                    420, FIRST_DUE);

            assertEquals(420, schedule.count());
            for (Instalment instalment : schedule.instalments()) {
                assertEquals(instalment.payment(),
                        instalment.principal().plus(instalment.interest()));
                assertEquals(instalment.closingBalance(),
                        instalment.openingBalance().minus(instalment.principal()));
            }
            assertTrue(schedule.instalments().get(419).isFinal());
        }
    }

    @Nested
    class EarlySettlement {

        @Test
        @DisplayName("settling early costs the outstanding balance, not the remaining instalments")
        void settlementIsTheBalance() {
            // Brazilian law entitles the borrower to a proportional rebate of interest that has not
            // accrued. Charging the sum of the remaining instalments would bill for time the
            // borrower is not taking.
            AmortizationSchedule schedule = AmortizationSchedule.price(
                    brl("10000.00"), InterestRate.percent("2", InterestRate.Period.MONTHLY),
                    12, FIRST_DUE);

            Money settlement = schedule.earlySettlement(6);
            assertEquals(schedule.balanceAfter(6), settlement);

            Money remainingPayments = Money.zero(Currencies.BRL);
            for (int number = 7; number <= 12; number++) {
                remainingPayments = remainingPayments.plus(schedule.instalment(number).payment());
            }
            assertTrue(settlement.isLessThan(remainingPayments));
            assertEquals(remainingPayments.minus(settlement), schedule.interestRebate(6));
        }

        @Test
        @DisplayName("settling after the last instalment costs nothing")
        void settlingAtTheEndIsFree() {
            AmortizationSchedule schedule = AmortizationSchedule.sac(
                    brl("5000.00"), InterestRate.percent("1.5", InterestRate.Period.MONTHLY),
                    10, FIRST_DUE);

            assertEquals(Money.zero(Currencies.BRL), schedule.earlySettlement(10));
            assertEquals(Money.zero(Currencies.BRL), schedule.interestRebate(10));
        }
    }
}
