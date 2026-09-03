package com.numeraire.lending;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TotalCostTest {

    private static final LocalDate RELEASED = LocalDate.of(2026, 3, 10);
    private static final LocalDate FIRST_DUE = LocalDate.of(2026, 4, 10);

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static AmortizationSchedule schedule() {
        return AmortizationSchedule.price(
                brl("10000.00"), InterestRate.percent("2", InterestRate.Period.MONTHLY),
                12, FIRST_DUE);
    }

    @Nested
    class TheInternalRateOfReturn {

        @Test
        @DisplayName("with no fees the CET is the contract rate")
        void withNoFeesItIsTheRate() {
            // The check that the solver is solving the right equation: a flow with no charges must
            // return exactly the rate the schedule was built at.
            TotalCost cost = TotalCost.fromSchedule(
                    schedule(), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL));

            assertEquals(0, cost.monthlyRate().setScale(6, RoundingMode.HALF_EVEN)
                    .compareTo(new BigDecimal("0.020000")), "got " + cost.monthlyRate());
            assertEquals(0, cost.monthlyPercent().compareTo(new BigDecimal("2.00")));
        }

        @Test
        @DisplayName("the present value is zero at the CET and monotonic around it")
        void presentValueIsMonotonic() {
            // What bisection relies on. If it were not monotonic the solver could converge on the
            // wrong root, and a CET that is occasionally nonsense is worse than a slow one.
            TotalCost cost = TotalCost.fromSchedule(
                    schedule(), brl("200.00"), Money.zero(Currencies.BRL));
            BigDecimal rate = cost.monthlyRate();

            assertTrue(cost.presentValue(rate).abs().compareTo(new BigDecimal("0.01")) < 0,
                    "the present value at the CET should be zero, got " + cost.presentValue(rate));

            BigDecimal previous = null;
            for (int basisPoints = 0; basisPoints <= 500; basisPoints += 25) {
                BigDecimal value = cost.presentValue(BigDecimal.valueOf(basisPoints, 4));
                if (previous != null) {
                    // It rises: the payments discount away as the rate grows, leaving the amount
                    // released. Assuming it falls is the easy mistake, and it inverts the search.
                    assertTrue(value.compareTo(previous) > 0,
                            "the present value must rise as the rate rises");
                }
                previous = value;
            }
        }

        @Test
        @DisplayName("a fee deducted up front raises the cost above the contract rate")
        void feesRaiseTheCost() {
            // The reason the CET exists. Before it was mandatory the headline rate could be cut to
            // nothing and made back on charges.
            TotalCost withFee = TotalCost.fromSchedule(
                    schedule(), brl("300.00"), Money.zero(Currencies.BRL));

            assertTrue(withFee.monthlyRate().compareTo(new BigDecimal("0.02")) > 0);
            assertTrue(withFee.annualPercent().compareTo(new BigDecimal("26.82")) > 0,
                    "the contract's 2 percent a month is 26.82 a year; the CET must exceed it");
        }

        @Test
        @DisplayName("adding the fee to the rate understates the cost")
        void addingFeesToTheRateIsWrong() {
            // The tempting shortcut. A fee paid at the outset is financed for the whole life of the
            // loan, so spreading it evenly across the term understates what it costs.
            Money fee = brl("300.00");
            TotalCost actual = TotalCost.fromSchedule(schedule(), fee, Money.zero(Currencies.BRL));

            // The shortcut: 3 percent of principal spread over twelve months is 0.25 a month.
            BigDecimal shortcut = new BigDecimal("0.02").add(new BigDecimal("0.0025"));

            assertTrue(actual.monthlyRate().compareTo(shortcut) > 0,
                    "the real CET " + actual.monthlyRate() + " should exceed the shortcut " + shortcut);
        }

        @Test
        @DisplayName("a charge bundled into each instalment costs less than the same money up front")
        void whenTheFeeIsPaidMatters() {
            // An opening fee deducted from the release is financed for the whole term; the same
            // total paid monthly is not. Different flows, different CETs, which is why the
            // regulation specifies what goes in rather than leaving it to the lender.
            Money upFront = brl("120.00");
            Money monthly = brl("10.00");

            TotalCost deducted = TotalCost.fromSchedule(
                    schedule(), upFront, Money.zero(Currencies.BRL));
            TotalCost spread = TotalCost.fromSchedule(
                    schedule(), Money.zero(Currencies.BRL), monthly);

            assertEquals(deducted.totalCost().currency(), spread.totalCost().currency());
            assertTrue(deducted.monthlyRate().compareTo(spread.monthlyRate()) > 0,
                    "the up-front charge costs more: " + deducted.monthlyRate()
                            + " against " + spread.monthlyRate());
        }

        @Test
        @DisplayName("the annual rate compounds the monthly one")
        void annualCompounds() {
            TotalCost cost = TotalCost.fromSchedule(
                    schedule(), Money.zero(Currencies.BRL), Money.zero(Currencies.BRL));

            BigDecimal expected = BigDecimal.ONE.add(cost.monthlyRate())
                    .pow(12, new java.math.MathContext(20, RoundingMode.HALF_EVEN))
                    .subtract(BigDecimal.ONE);
            assertEquals(0, cost.annualRate().compareTo(expected));
            assertEquals(0, cost.annualPercent().compareTo(new BigDecimal("26.82")),
                    "got " + cost.annualPercent());
        }

        @Test
        @DisplayName("a flow that pays back less than it lent has no cost to report")
        void refusesAFlowWithNoCost() {
            List<Money> payments = new ArrayList<>();
            payments.add(brl("100.00"));

            assertThrows(IllegalStateException.class,
                    () -> TotalCost.of(brl("1000.00"), payments).monthlyRate());
        }

        @Test
        @DisplayName("the totals add up")
        void totals() {
            TotalCost cost = TotalCost.fromSchedule(
                    schedule(), brl("200.00"), brl("15.00"));

            assertEquals(brl("9800.00"), cost.released());
            assertEquals(12, cost.payments().size());
            assertEquals(cost.totalPaid().minus(cost.released()), cost.totalCost());
        }
    }

    @Nested
    class TheTax {

        @Test
        @DisplayName("the fixed component is a flat percentage of the principal")
        void fixedComponent() {
            assertEquals(brl("38.00"), Iof.forIndividual().fixedComponent(brl("10000.00")));
            assertEquals(Money.zero(Currencies.BRL), Iof.none().fixedComponent(brl("10000.00")));
        }

        @Test
        @DisplayName("the daily component is capped at a year, however long the loan runs")
        void dailyComponentIsCapped() {
            // The part that gets missed, and missing it overcharges every loan longer than a year.
            // A five-year loan pays the daily rate for one year, not five.
            Iof iof = Iof.forIndividual();
            Money principal = brl("10000.00");

            Money oneYear = iof.dailyComponent(principal, RELEASED, RELEASED.plusDays(365));
            Money fiveYears = iof.dailyComponent(principal, RELEASED, RELEASED.plusDays(1825));

            assertEquals(oneYear, fiveYears, "the cap makes them the same");
            assertEquals(brl("299.30"), oneYear, "365 days at 0.0082 percent on 10,000");
        }

        @Test
        @DisplayName("a shorter loan pays proportionally less")
        void shortLoansPayLess() {
            Iof iof = Iof.forIndividual();
            Money thirtyDays = iof.dailyComponent(brl("10000.00"), RELEASED, RELEASED.plusDays(30));

            assertEquals(brl("24.60"), thirtyDays);
            assertTrue(thirtyDays.isLessThan(
                    iof.dailyComponent(brl("10000.00"), RELEASED, RELEASED.plusDays(60))));
        }

        @Test
        @DisplayName("the tax is charged per instalment, not on the whole principal for the term")
        void chargedPerInstalment() {
            // The later instalments are outstanding longer and carry more tax. Applying the daily
            // rate to the full principal over the full term overstates it by a wide margin, since
            // most of the principal is repaid long before maturity.
            AmortizationSchedule loan = schedule();
            Iof iof = Iof.forIndividual();

            Money actual = iof.on(loan, RELEASED);
            Money naive = iof.fixedComponent(loan.principal())
                    .plus(iof.dailyComponent(loan.principal(), RELEASED, FIRST_DUE.plusMonths(11)));

            assertTrue(actual.isLessThan(naive),
                    "per instalment " + actual + " must be less than the naive " + naive);
            assertTrue(actual.isGreaterThan(iof.fixedComponent(loan.principal())));
        }

        @Test
        @DisplayName("a company pays half the daily rate an individual does")
        void companiesPayLess() {
            AmortizationSchedule loan = schedule();
            Money individual = Iof.forIndividual().on(loan, RELEASED);
            Money company = Iof.forCompany().on(loan, RELEASED);

            assertTrue(company.isLessThan(individual));
            assertEquals(Iof.forIndividual().fixedComponent(loan.principal()),
                    Iof.forCompany().fixedComponent(loan.principal()),
                    "the fixed component is the same");
        }

        @Test
        @DisplayName("a due date on or before the release attracts no daily tax")
        void noDaysNoTax() {
            Iof iof = Iof.forIndividual();
            assertEquals(Money.zero(Currencies.BRL),
                    iof.dailyComponent(brl("10000.00"), RELEASED, RELEASED));
            assertEquals(Money.zero(Currencies.BRL),
                    iof.dailyComponent(brl("10000.00"), RELEASED, RELEASED.minusDays(1)));
        }

        @Test
        @DisplayName("the tax raises the CET, which is the whole reason it is disclosed together")
        void taxFeedsIntoTheCet() {
            AmortizationSchedule loan = schedule();
            Money tax = Iof.forIndividual().on(loan, RELEASED);

            TotalCost withoutTax = TotalCost.fromSchedule(
                    loan, Money.zero(Currencies.BRL), Money.zero(Currencies.BRL));
            TotalCost withTax = TotalCost.fromSchedule(
                    loan, tax, Money.zero(Currencies.BRL));

            assertTrue(withTax.monthlyRate().compareTo(withoutTax.monthlyRate()) > 0);
            assertTrue(withTax.annualPercent().compareTo(new BigDecimal("30")) > 0,
                    "a 2 percent monthly loan with IOF exceeds 30 percent a year, got "
                            + withTax.annualPercent());
        }
    }
}
