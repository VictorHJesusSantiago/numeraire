package com.numeraire.lending;

import com.numeraire.common.money.Money;
import com.numeraire.regulatory.ExpectedCreditLoss;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * How far behind a loan is, and what that means for the provision against it.
 *
 * <p>Days past due is measured from <b>the oldest unpaid instalment</b>, not from the most recent
 * one. A borrower who misses January and then pays February, March and April in full is ninety days
 * past due, not current -- and a system measuring from the latest missed payment reports the
 * account as healthy while a third of the balance has not been paid. That is the single commonest
 * defect in a delinquency calculation and it systematically understates a portfolio's arrears.
 *
 * <p>The buckets are the industry's, and the ninety-day line is the one that matters: it is the
 * regulatory definition of default under Basel and the trigger for stage 3 under IFRS 9. Crossing
 * it changes the provision from twelve months of expected loss to lifetime, which on a mortgage is
 * a step change rather than a gradual increase.
 *
 * <p><b>Curing is not symmetric with falling behind.</b> An account that pays off its arrears does
 * not return to stage 1 immediately -- the standard expects evidence that the improvement is
 * durable, and a probation period is normal. Letting an account cure on a single payment is how a
 * portfolio of chronically late borrowers reports as performing.
 */
public final class Delinquency {

    /** The probation an account serves before it is treated as performing again. */
    public static final int CURE_PERIOD_DAYS = 90;

    private final Money outstandingBalance;
    private final List<MissedInstalment> missed = new ArrayList<>();
    private LocalDate curedFrom;

    /** One instalment that was due and not paid in full. */
    public record MissedInstalment(int number, LocalDate dueDate, Money amountDue, Money amountPaid) {

        public MissedInstalment {
            Objects.requireNonNull(dueDate, "dueDate");
            Objects.requireNonNull(amountDue, "amountDue");
            Objects.requireNonNull(amountPaid, "amountPaid");
            if (amountPaid.isGreaterThan(amountDue)) {
                throw new IllegalArgumentException(
                        "an instalment cannot be overpaid into arrears");
            }
        }

        public Money shortfall() {
            return amountDue.minus(amountPaid);
        }

        public boolean isOutstanding() {
            return shortfall().isPositive();
        }

        public long daysPastDueAt(LocalDate on) {
            return Math.max(0, ChronoUnit.DAYS.between(dueDate, on));
        }
    }

    /** The buckets a portfolio is reported in. */
    public enum Bucket {
        CURRENT(0, "em dia"),
        ONE_TO_THIRTY(1, "1 a 30 dias"),
        THIRTY_ONE_TO_SIXTY(31, "31 a 60 dias"),
        SIXTY_ONE_TO_NINETY(61, "61 a 90 dias"),
        NINETY_ONE_TO_ONE_EIGHTY(91, "91 a 180 dias"),
        OVER_ONE_EIGHTY(181, "acima de 180 dias");

        private final int fromDays;
        private final String label;

        Bucket(int fromDays, String label) {
            this.fromDays = fromDays;
            this.label = label;
        }

        public int fromDays() {
            return fromDays;
        }

        public String label() {
            return label;
        }

        /**
         * Whether this bucket is default under the regulatory definition.
         *
         * <p>Ninety days, and it is the same line Basel and IFRS 9 both draw.
         */
        public boolean isDefault() {
            return fromDays >= 91;
        }

        public static Bucket of(long daysPastDue) {
            if (daysPastDue <= 0) {
                return CURRENT;
            }
            if (daysPastDue <= 30) {
                return ONE_TO_THIRTY;
            }
            if (daysPastDue <= 60) {
                return THIRTY_ONE_TO_SIXTY;
            }
            if (daysPastDue <= 90) {
                return SIXTY_ONE_TO_NINETY;
            }
            return daysPastDue <= 180 ? NINETY_ONE_TO_ONE_EIGHTY : OVER_ONE_EIGHTY;
        }
    }

    public Delinquency(Money outstandingBalance) {
        this.outstandingBalance = Objects.requireNonNull(outstandingBalance, "outstandingBalance");
    }

    public Delinquency record(MissedInstalment instalment) {
        missed.add(instalment);
        return this;
    }

    public Delinquency missedInFull(int number, LocalDate dueDate, Money amountDue) {
        return record(new MissedInstalment(number, dueDate, amountDue,
                Money.zero(amountDue.currency())));
    }

    /** An account that has paid off its arrears, from the given date. */
    public Delinquency cured(LocalDate from) {
        this.curedFrom = from;
        return this;
    }

    // ------------------------------------------------------------------ the measure

    /**
     * Days past due, measured from the oldest unpaid instalment.
     *
     * <p>Not the most recent. A borrower who misses January and pays February onward is ninety days
     * past due, not current, and measuring from the latest miss reports the account as healthy
     * while a third of the balance is unpaid.
     */
    public long daysPastDue(LocalDate on) {
        long worst = 0;
        for (MissedInstalment instalment : missed) {
            if (instalment.isOutstanding()) {
                worst = Math.max(worst, instalment.daysPastDueAt(on));
            }
        }
        return worst;
    }

    public Bucket bucket(LocalDate on) {
        return Bucket.of(daysPastDue(on));
    }

    /** Everything unpaid across every missed instalment. */
    public Money arrears() {
        Money total = Money.zero(outstandingBalance.currency());
        for (MissedInstalment instalment : missed) {
            total = total.plus(instalment.shortfall());
        }
        return total;
    }

    public int outstandingInstalments() {
        return (int) missed.stream().filter(MissedInstalment::isOutstanding).count();
    }

    /** Whether the account is in default under the regulatory definition. */
    public boolean isInDefault(LocalDate on) {
        return bucket(on).isDefault();
    }

    // ------------------------------------------------------------------ the stage

    /**
     * Where this account sits under IFRS 9, and therefore what it is provisioned at.
     *
     * <p>Thirty days is the rebuttable presumption of a significant increase in credit risk, and
     * ninety is default. Both are presumptions rather than rules, and a lender with evidence can
     * argue either way -- but a lender that simply ignores them is not applying the standard.
     */
    public ExpectedCreditLoss.Stage stage(LocalDate on) {
        if (curedFrom != null && !on.isBefore(curedFrom)) {
            long sinceCure = ChronoUnit.DAYS.between(curedFrom, on);
            if (sinceCure >= CURE_PERIOD_DAYS) {
                return ExpectedCreditLoss.Stage.PERFORMING;
            }
            // Serving probation. The standard expects evidence that the improvement is durable, and
            // letting an account cure on a single payment reports chronic late payers as
            // performing.
            return ExpectedCreditLoss.Stage.UNDERPERFORMING;
        }

        long days = daysPastDue(on);
        if (days >= 91) {
            return ExpectedCreditLoss.Stage.IMPAIRED;
        }
        if (days >= 30) {
            return ExpectedCreditLoss.Stage.UNDERPERFORMING;
        }
        return ExpectedCreditLoss.Stage.PERFORMING;
    }

    /** How long the account still has to serve before it is treated as performing. */
    public long probationRemaining(LocalDate on) {
        if (curedFrom == null) {
            return 0;
        }
        long served = ChronoUnit.DAYS.between(curedFrom, on);
        return Math.max(0, CURE_PERIOD_DAYS - served);
    }

    // ------------------------------------------------------------------ the provision

    /**
     * The provision required, from the stage this account is in.
     *
     * <p>The parameters are the lender's own model. What this method contributes is the connection:
     * the days past due decide the stage, and the stage decides the horizon, and the horizon is
     * what makes the number move.
     */
    public ExpectedCreditLoss provision(
            LocalDate on,
            BigDecimal probabilityOfDefault,
            BigDecimal lossGivenDefault,
            BigDecimal effectiveInterestRate,
            int remainingMonths) {
        return new ExpectedCreditLoss(
                stage(on),
                probabilityOfDefault,
                lossGivenDefault,
                outstandingBalance,
                effectiveInterestRate,
                remainingMonths);
    }

    /**
     * The regulatory minimum provision for the bucket, under the Brazilian rules.
     *
     * <p>Resolution 2.682 sets a floor by arrears bucket regardless of what the lender's own model
     * says: from nothing at AA to a hundred percent at H. It is a blunt instrument and it exists
     * because internal models are optimistic in exactly the circumstances where optimism is
     * cheapest.
     */
    public BigDecimal regulatoryMinimumRate(LocalDate on) {
        long days = daysPastDue(on);
        if (days <= 14) {
            return new BigDecimal("0.005");
        }
        if (days <= 30) {
            return new BigDecimal("0.01");
        }
        if (days <= 60) {
            return new BigDecimal("0.03");
        }
        if (days <= 90) {
            return new BigDecimal("0.10");
        }
        if (days <= 120) {
            return new BigDecimal("0.30");
        }
        if (days <= 150) {
            return new BigDecimal("0.50");
        }
        if (days <= 180) {
            return new BigDecimal("0.70");
        }
        return BigDecimal.ONE;
    }

    /** The floor in money. The provision taken is the greater of this and the model's. */
    public Money regulatoryMinimum(LocalDate on) {
        return outstandingBalance.times(
                regulatoryMinimumRate(on), java.math.RoundingMode.CEILING);
    }

    public Money outstandingBalance() {
        return outstandingBalance;
    }

    public List<MissedInstalment> missedInstalments() {
        return List.copyOf(missed);
    }

    @Override
    public String toString() {
        return "Delinquency[" + outstandingBalance + ", arrears " + arrears()
                + ", " + outstandingInstalments() + " instalments outstanding]";
    }
}
