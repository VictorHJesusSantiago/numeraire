package com.numeraire.lending;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.regulatory.ExpectedCreditLoss;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class DelinquencyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 4, 15);

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    @Nested
    class TheMeasure {

        @Test
        @DisplayName("days past due runs from the oldest unpaid instalment, not the newest")
        void measuredFromTheOldest() {
            // The single commonest defect in a delinquency calculation. A borrower who misses
            // January and pays February onward is ninety days past due, not current -- and
            // measuring from the latest miss reports the account as healthy while a third of the
            // balance is unpaid.
            Delinquency account = new Delinquency(brl("30000.00"))
                    .missedInFull(1, LocalDate.of(2026, 1, 15), brl("1000.00"));

            assertEquals(90, account.daysPastDue(TODAY));
            assertEquals(Delinquency.Bucket.SIXTY_ONE_TO_NINETY, account.bucket(TODAY));

            // Paying the later instalments changes nothing about the oldest.
            account.record(new Delinquency.MissedInstalment(
                    2, LocalDate.of(2026, 2, 15), brl("1000.00"), brl("1000.00")));
            assertEquals(90, account.daysPastDue(TODAY));
        }

        @Test
        @DisplayName("a fully paid instalment does not count towards arrears")
        void paidInstalmentsDrop() {
            Delinquency account = new Delinquency(brl("30000.00"))
                    .record(new Delinquency.MissedInstalment(
                            1, LocalDate.of(2026, 1, 15), brl("1000.00"), brl("1000.00")))
                    .missedInFull(2, LocalDate.of(2026, 3, 15), brl("1000.00"));

            assertEquals(31, account.daysPastDue(TODAY));
            assertEquals(brl("1000.00"), account.arrears());
            assertEquals(1, account.outstandingInstalments());
        }

        @Test
        @DisplayName("a part payment leaves the shortfall in arrears")
        void partPayments() {
            Delinquency account = new Delinquency(brl("30000.00"))
                    .record(new Delinquency.MissedInstalment(
                            1, LocalDate.of(2026, 1, 15), brl("1000.00"), brl("400.00")));

            assertEquals(brl("600.00"), account.arrears());
            assertTrue(account.missedInstalments().get(0).isOutstanding());
            assertEquals(90, account.daysPastDue(TODAY), "still outstanding, still ageing");
        }

        @Test
        @DisplayName("arrears total every shortfall across every instalment")
        void arrearsAccumulate() {
            Delinquency account = new Delinquency(brl("30000.00"))
                    .missedInFull(1, LocalDate.of(2026, 1, 15), brl("1000.00"))
                    .missedInFull(2, LocalDate.of(2026, 2, 15), brl("1000.00"))
                    .missedInFull(3, LocalDate.of(2026, 3, 15), brl("1000.00"));

            assertEquals(brl("3000.00"), account.arrears());
            assertEquals(3, account.outstandingInstalments());
        }

        @Test
        @DisplayName("an account with nothing missed is current")
        void currentAccounts() {
            Delinquency account = new Delinquency(brl("30000.00"));

            assertEquals(0, account.daysPastDue(TODAY));
            assertEquals(Delinquency.Bucket.CURRENT, account.bucket(TODAY));
            assertFalse(account.isInDefault(TODAY));
            assertEquals(ExpectedCreditLoss.Stage.PERFORMING, account.stage(TODAY));
        }

        @Test
        @DisplayName("the buckets divide where the industry divides them")
        void buckets() {
            assertEquals(Delinquency.Bucket.CURRENT, Delinquency.Bucket.of(0));
            assertEquals(Delinquency.Bucket.ONE_TO_THIRTY, Delinquency.Bucket.of(30));
            assertEquals(Delinquency.Bucket.THIRTY_ONE_TO_SIXTY, Delinquency.Bucket.of(31));
            assertEquals(Delinquency.Bucket.SIXTY_ONE_TO_NINETY, Delinquency.Bucket.of(90));
            assertEquals(Delinquency.Bucket.NINETY_ONE_TO_ONE_EIGHTY, Delinquency.Bucket.of(91));
            assertEquals(Delinquency.Bucket.OVER_ONE_EIGHTY, Delinquency.Bucket.of(181));
        }

        @Test
        @DisplayName("ninety days is default, and it is the same line Basel and IFRS 9 draw")
        void ninetyDaysIsDefault() {
            assertFalse(Delinquency.Bucket.SIXTY_ONE_TO_NINETY.isDefault());
            assertTrue(Delinquency.Bucket.NINETY_ONE_TO_ONE_EIGHTY.isDefault());
            assertTrue(Delinquency.Bucket.OVER_ONE_EIGHTY.isDefault());

            Delinquency account = new Delinquency(brl("30000.00"))
                    .missedInFull(1, LocalDate.of(2026, 1, 14), brl("1000.00"));
            assertEquals(91, account.daysPastDue(TODAY));
            assertTrue(account.isInDefault(TODAY));
        }
    }

    @Nested
    class Staging {

        @Test
        @DisplayName("thirty days moves it to stage 2 and ninety to stage 3")
        void stagesFollowArrears() {
            // Both are rebuttable presumptions rather than rules, and a lender that simply ignores
            // them is not applying the standard.
            Money balance = brl("300000.00");

            assertEquals(ExpectedCreditLoss.Stage.PERFORMING,
                    new Delinquency(balance)
                            .missedInFull(1, TODAY.minusDays(29), brl("1000.00"))
                            .stage(TODAY));
            assertEquals(ExpectedCreditLoss.Stage.UNDERPERFORMING,
                    new Delinquency(balance)
                            .missedInFull(1, TODAY.minusDays(30), brl("1000.00"))
                            .stage(TODAY));
            assertEquals(ExpectedCreditLoss.Stage.IMPAIRED,
                    new Delinquency(balance)
                            .missedInFull(1, TODAY.minusDays(91), brl("1000.00"))
                            .stage(TODAY));
        }

        @Test
        @DisplayName("curing is not symmetric: the account serves probation first")
        void curingTakesTime() {
            // Letting an account cure on a single payment reports a portfolio of chronically late
            // borrowers as performing.
            Delinquency account = new Delinquency(brl("300000.00"))
                    .missedInFull(1, TODAY.minusDays(120), brl("1000.00"))
                    .cured(TODAY);

            assertEquals(ExpectedCreditLoss.Stage.UNDERPERFORMING, account.stage(TODAY),
                    "not straight back to performing");
            assertEquals(90, account.probationRemaining(TODAY));

            assertEquals(ExpectedCreditLoss.Stage.UNDERPERFORMING,
                    account.stage(TODAY.plusDays(89)));
            assertEquals(ExpectedCreditLoss.Stage.PERFORMING,
                    account.stage(TODAY.plusDays(90)));
            assertEquals(0, account.probationRemaining(TODAY.plusDays(90)));
        }

        @Test
        @DisplayName("the stage decides the provision, and crossing ninety days is a step change")
        void theProvisionFollowsTheStage() {
            // On a mortgage the move from twelve months to lifetime is a step change rather than a
            // gradual increase, which is what makes IFRS 9 procyclical.
            Money balance = brl("300000.00");
            BigDecimal pd = new BigDecimal("0.02");
            BigDecimal lgd = new BigDecimal("0.30");
            BigDecimal eir = new BigDecimal("0.10");

            Money performing = new Delinquency(balance)
                    .missedInFull(1, TODAY.minusDays(10), brl("2000.00"))
                    .provision(TODAY, pd, lgd, eir, 240)
                    .allowance();

            Money impaired = new Delinquency(balance)
                    .missedInFull(1, TODAY.minusDays(120), brl("2000.00"))
                    .provision(TODAY, pd, lgd, eir, 240)
                    .allowance();

            assertTrue(impaired.isGreaterThan(performing));
            assertTrue(impaired.ratioTo(performing, 2).compareTo(new BigDecimal("5")) > 0,
                    "the provision multiplies several times over, got "
                            + impaired.ratioTo(performing, 2));
        }
    }

    @Nested
    class TheRegulatoryFloor {

        @Test
        @DisplayName("the Brazilian rules set a minimum by bucket regardless of the model")
        void floorsByBucket() {
            // A blunt instrument, and it exists because internal models are optimistic in exactly
            // the circumstances where optimism is cheapest.
            Money balance = brl("100000.00");

            assertEquals(0, new Delinquency(balance).regulatoryMinimumRate(TODAY)
                    .compareTo(new BigDecimal("0.005")));
            assertEquals(0, new Delinquency(balance)
                    .missedInFull(1, TODAY.minusDays(45), brl("1000.00"))
                    .regulatoryMinimumRate(TODAY).compareTo(new BigDecimal("0.03")));
            assertEquals(0, new Delinquency(balance)
                    .missedInFull(1, TODAY.minusDays(100), brl("1000.00"))
                    .regulatoryMinimumRate(TODAY).compareTo(new BigDecimal("0.30")));
            assertEquals(0, new Delinquency(balance)
                    .missedInFull(1, TODAY.minusDays(200), brl("1000.00"))
                    .regulatoryMinimumRate(TODAY).compareTo(BigDecimal.ONE));
        }

        @Test
        @DisplayName("a loan more than 180 days down is provisioned in full")
        void writtenDownEntirely() {
            Delinquency account = new Delinquency(brl("100000.00"))
                    .missedInFull(1, TODAY.minusDays(200), brl("1000.00"));

            assertEquals(brl("100000.00"), account.regulatoryMinimum(TODAY));
        }

        @Test
        @DisplayName("the floor rises monotonically with the arrears")
        void floorIsMonotonic() {
            BigDecimal previous = BigDecimal.ZERO;
            for (int days : new int[] {0, 14, 30, 60, 90, 120, 150, 180, 365}) {
                BigDecimal rate = new Delinquency(brl("100000.00"))
                        .missedInFull(1, TODAY.minusDays(days), brl("1000.00"))
                        .regulatoryMinimumRate(TODAY);
                assertTrue(rate.compareTo(previous) >= 0,
                        "the floor fell at " + days + " days: " + rate + " after " + previous);
                previous = rate;
            }
        }
    }
}
