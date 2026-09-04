package com.numeraire.treasury;

import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The recolhimento compulsório: the share of deposits a bank must leave at the central bank.
 *
 * <p>Brazil's requirement is among the highest in the world -- twenty percent on demand deposits
 * against two percent in the euro area -- and it is a monetary policy instrument rather than a
 * prudential one. Raising it drains liquidity from the system without touching the policy rate,
 * which is why BACEN moves it in crises.
 *
 * <p>Two features decide how a treasury actually manages it:
 *
 * <ol>
 *   <li><b>It is met on average over a period, not every day.</b> A bank can be below the
 *       requirement on Tuesday if it is above it on Wednesday, provided the average over the
 *       fortnight holds. That averaging is what makes the interbank market work: a bank short today
 *       borrows overnight rather than selling assets, and the lender is a bank that is long.
 *   <li><b>The base is a lagged average of deposits</b>, not today's balance. A bank cannot escape
 *       the requirement by shedding deposits on the calculation date, and it knows its obligation
 *       before the period it applies to -- which is the point, because an obligation computed on
 *       the day it binds cannot be planned for.
 * </ol>
 *
 * <p>The remuneration matters too: demand deposit reserves earn nothing, so the requirement is a
 * tax on demand deposits specifically, and it is a large part of why the spread between what a
 * Brazilian bank pays on a current account and charges on a loan is what it is.
 */
public final class ReserveRequirement {

    /** The current rates. They are set by BACEN circular and move. */
    public static final BigDecimal DEMAND_DEPOSIT_RATE = new BigDecimal("0.20");
    public static final BigDecimal SAVINGS_RATE = new BigDecimal("0.20");
    public static final BigDecimal TERM_DEPOSIT_RATE = new BigDecimal("0.17");

    private final BigDecimal demandRate;
    private final BigDecimal savingsRate;
    private final BigDecimal termRate;
    private final Money exemption;

    public ReserveRequirement(
            BigDecimal demandRate, BigDecimal savingsRate, BigDecimal termRate, Money exemption) {
        this.demandRate = Objects.requireNonNull(demandRate, "demandRate");
        this.savingsRate = Objects.requireNonNull(savingsRate, "savingsRate");
        this.termRate = Objects.requireNonNull(termRate, "termRate");
        this.exemption = Objects.requireNonNull(exemption, "exemption");
    }

    /**
     * The Brazilian rates, with the deduction small institutions get.
     *
     * <p>The exemption exists so the requirement does not fall hardest on the banks least able to
     * bear it, and it is why a small institution's effective rate is well below the headline one.
     */
    public static ReserveRequirement brazil(Money exemption) {
        return new ReserveRequirement(
                DEMAND_DEPOSIT_RATE, SAVINGS_RATE, TERM_DEPOSIT_RATE, exemption);
    }

    /** What the bank holds, by type, averaged over the calculation period. */
    public record DepositBase(Money demand, Money savings, Money term) {

        public DepositBase {
            Objects.requireNonNull(demand, "demand");
            Objects.requireNonNull(savings, "savings");
            Objects.requireNonNull(term, "term");
        }

        public Money total() {
            return demand.plus(savings).plus(term);
        }
    }

    /**
     * The requirement for a deposit base.
     *
     * <p>The exemption is deducted from the demand base before the rate applies, not from the
     * result -- which matters, because deducting it afterwards gives a different and smaller
     * number.
     */
    public Money required(DepositBase base) {
        Money demandAfterExemption = base.demand().isGreaterThan(exemption)
                ? base.demand().minus(exemption)
                : Money.zero(base.demand().currency());

        return demandAfterExemption.times(demandRate, RoundingMode.CEILING)
                .plus(base.savings().times(savingsRate, RoundingMode.CEILING))
                .plus(base.term().times(termRate, RoundingMode.CEILING));
    }

    /** The requirement as a share of the whole deposit base. */
    public BigDecimal effectiveRate(DepositBase base) {
        if (base.total().isZero()) {
            return BigDecimal.ZERO;
        }
        return required(base).ratioTo(base.total(), 6);
    }

    // ------------------------------------------------------------------ the period

    /**
     * Whether the requirement was met on average across a period.
     *
     * <p>Average, not every day. A bank below on Tuesday and above on Wednesday complies, and that
     * averaging is what makes the overnight interbank market work: a bank short today borrows
     * rather than selling assets.
     */
    public Compliance assess(DepositBase base, List<DailyBalance> balances) {
        if (balances.isEmpty()) {
            throw new IllegalArgumentException("a period with no days cannot be assessed");
        }
        Money requirement = required(base);

        long total = 0;
        Money worstDay = null;
        LocalDate worstDate = null;
        List<LocalDate> daysBelow = new ArrayList<>();

        for (DailyBalance balance : balances) {
            total += balance.balance().minorUnits();
            if (balance.balance().isLessThan(requirement)) {
                daysBelow.add(balance.date());
            }
            if (worstDay == null || balance.balance().isLessThan(worstDay)) {
                worstDay = balance.balance();
                worstDate = balance.date();
            }
        }

        Money average = Money.ofMinor(total / balances.size(), requirement.currency());
        Money deficiency = average.isLessThan(requirement)
                ? requirement.minus(average)
                : Money.zero(requirement.currency());

        return new Compliance(requirement, average, deficiency, daysBelow, worstDay, worstDate);
    }

    /** The balance at the central bank on one day. */
    public record DailyBalance(LocalDate date, Money balance) {
    }

    /** How the period went. */
    public record Compliance(
            Money required,
            Money averageHeld,
            Money deficiency,
            List<LocalDate> daysBelowRequirement,
            Money lowestBalance,
            LocalDate lowestOn) {

        public Compliance {
            daysBelowRequirement = List.copyOf(daysBelowRequirement);
        }

        /** Whether the average met the requirement, which is the test that counts. */
        public boolean isCompliant() {
            return deficiency.isZero();
        }

        /**
         * Whether the bank was below on some days.
         *
         * <p>Not a breach on its own. A treasury that never dips is holding more than it needs, and
         * the reserve earns nothing.
         */
        public boolean dippedIntraPeriod() {
            return !daysBelowRequirement.isEmpty();
        }

        /** The excess held above the requirement: money earning nothing. */
        public Money excess() {
            return averageHeld.isGreaterThan(required)
                    ? averageHeld.minus(required)
                    : Money.zero(required.currency());
        }
    }

    public BigDecimal demandRate() {
        return demandRate;
    }

    public Money exemption() {
        return exemption;
    }

    @Override
    public String toString() {
        return "ReserveRequirement[demand " + demandRate.multiply(BigDecimal.valueOf(100))
                + "%, savings " + savingsRate.multiply(BigDecimal.valueOf(100))
                + "%, term " + termRate.multiply(BigDecimal.valueOf(100))
                + "%, exemption " + exemption + "]";
    }
}
