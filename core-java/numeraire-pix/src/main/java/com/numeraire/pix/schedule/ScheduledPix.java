package com.numeraire.pix.schedule;

import com.numeraire.common.money.Money;
import com.numeraire.common.time.BusinessCalendar;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Pix Agendado and Pix Automático: a payment that happens later, and one that keeps happening.
 *
 * <p>The rule that decides everything: <b>the balance is checked when the payment executes, not
 * when it is scheduled.</b> A customer who schedules a payment for the tenth and spends the money
 * on the ninth has a payment that fails, and no amount of checking at the moment of scheduling
 * changes that. A system that reserves the money instead has taken it from a customer who has not
 * paid anything yet, for a week.
 *
 * <p>That leaves the failure to be handled rather than prevented, and how it is handled is the
 * difference between a good product and a bad one:
 *
 * <ul>
 *   <li><b>A scheduled payment that fails is retried on the next business days</b>, not abandoned
 *       and not retried forever. Three attempts is the convention.
 *   <li><b>The customer is told before it executes</b>, not after it fails. A notification the
 *       evening before is what lets them move money across, and it is the single thing that most
 *       reduces failure.
 * </ul>
 *
 * <p>Pix Automático adds a standing authorisation: the payee initiates and the payer's bank pays
 * within limits the payer set. It is direct debit on Pix rails, and it carries the same protection
 * the Brazilian direct debit does -- the authorisation lives at the payer's bank, so an
 * unauthorised collection never moves money.
 */
public final class ScheduledPix {

    /** How many business days a failed payment is retried for. */
    public static final int RETRY_ATTEMPTS = 3;

    /** How long before execution the customer is warned. */
    public static final int NOTICE_DAYS = 1;

    private final String scheduleId;
    private final Money amount;
    private final LocalDate firstExecution;
    private final Recurrence recurrence;
    private final Money perExecutionLimit;
    private final BusinessCalendar calendar;

    private Status status = Status.SCHEDULED;
    private final List<Attempt> attempts = new ArrayList<>();

    public enum Recurrence {
        /** One payment, on one date. */
        ONCE,
        /** Every month on the same day. */
        MONTHLY,
        /** Every week. */
        WEEKLY
    }

    public enum Status {
        SCHEDULED,
        /** Every execution succeeded, or the single one did. */
        COMPLETED,
        /** The attempts ran out. */
        FAILED,
        /** The customer cancelled it. */
        CANCELLED
    }

    /** One attempt to execute. */
    public record Attempt(LocalDate on, boolean succeeded, String reason) {
    }

    public ScheduledPix(
            String scheduleId, Money amount, LocalDate firstExecution, Recurrence recurrence,
            Money perExecutionLimit, BusinessCalendar calendar) {
        this.scheduleId = Objects.requireNonNull(scheduleId, "scheduleId");
        this.amount = Objects.requireNonNull(amount, "amount");
        this.firstExecution = Objects.requireNonNull(firstExecution, "firstExecution");
        this.recurrence = Objects.requireNonNull(recurrence, "recurrence");
        this.calendar = Objects.requireNonNull(calendar, "calendar");
        this.perExecutionLimit = perExecutionLimit;

        if (!amount.isPositive()) {
            throw new IllegalArgumentException("a scheduled payment is a positive amount");
        }
        if (perExecutionLimit != null && amount.isGreaterThan(perExecutionLimit)) {
            throw new IllegalArgumentException("the amount " + amount
                    + " is above the limit the payer set of " + perExecutionLimit);
        }
    }

    /**
     * When the customer should be told.
     *
     * <p>Before it executes, not after it fails. A notification the evening before is what lets
     * them move money across, and it is the single thing that most reduces failure.
     */
    public LocalDate noticeDate() {
        return calendar.shift(firstExecution, -NOTICE_DAYS);
    }

    /**
     * The date a payment scheduled for a non-business day actually runs.
     *
     * <p>Forward to the next business day. A customer scheduling for a Saturday expects it on the
     * Monday, and running it on the Friday takes the money before they have it.
     */
    public LocalDate effectiveExecutionDate(LocalDate requested) {
        return calendar.following(requested);
    }

    /**
     * Attempts the payment.
     *
     * <p>The balance is the caller's to supply, and it is the balance at this moment rather than at
     * scheduling. That is the whole rule: reserving at schedule time takes money from a customer
     * who has not paid anything yet.
     */
    public Attempt execute(LocalDate on, Money availableBalance) {
        if (status != Status.SCHEDULED) {
            throw new IllegalStateException("this schedule is " + status);
        }
        if (attempts.size() >= RETRY_ATTEMPTS) {
            throw new IllegalStateException("the attempts are exhausted");
        }

        Attempt attempt;
        if (availableBalance.isLessThan(amount)) {
            attempt = new Attempt(on, false, "saldo insuficiente: " + availableBalance);
            attempts.add(attempt);
            if (attempts.size() >= RETRY_ATTEMPTS) {
                status = Status.FAILED;
            }
        } else {
            attempt = new Attempt(on, true, null);
            attempts.add(attempt);
            if (recurrence == Recurrence.ONCE) {
                status = Status.COMPLETED;
            }
        }
        return attempt;
    }

    /**
     * When the next attempt happens after a failure.
     *
     * <p>The next business day, not the next calendar one: retrying on a Sunday achieves nothing
     * because nothing settles.
     */
    public Optional<LocalDate> nextAttempt(LocalDate after) {
        if (status != Status.SCHEDULED || attempts.isEmpty()) {
            return Optional.empty();
        }
        if (attempts.get(attempts.size() - 1).succeeded()) {
            return Optional.empty();
        }
        if (attempts.size() >= RETRY_ATTEMPTS) {
            return Optional.empty();
        }
        return Optional.of(calendar.nextBusinessDay(after));
    }

    /** The next execution of a recurring schedule. */
    public Optional<LocalDate> nextExecution(LocalDate after) {
        if (recurrence == Recurrence.ONCE || status != Status.SCHEDULED) {
            return Optional.empty();
        }
        LocalDate next = recurrence == Recurrence.MONTHLY
                ? after.plusMonths(1)
                : after.plusWeeks(1);
        return Optional.of(calendar.following(next));
    }

    /** The customer cancels. Immediately effective, before the next execution. */
    public void cancel() {
        if (status == Status.COMPLETED) {
            throw new IllegalStateException("a completed schedule has nothing to cancel");
        }
        status = Status.CANCELLED;
    }

    /**
     * Whether an authorisation the payee initiates is honoured.
     *
     * <p>Pix Automático carries the same protection the Brazilian direct debit does: the
     * authorisation lives at the payer's bank, so an unauthorised collection never moves money
     * rather than moving it and being reversed.
     */
    public boolean honoursCollection(Money requested) {
        if (status != Status.SCHEDULED) {
            return false;
        }
        return perExecutionLimit == null || !requested.isGreaterThan(perExecutionLimit);
    }

    public String scheduleId() {
        return scheduleId;
    }

    public Money amount() {
        return amount;
    }

    public Recurrence recurrence() {
        return recurrence;
    }

    public Status status() {
        return status;
    }

    public List<Attempt> attempts() {
        return List.copyOf(attempts);
    }

    public Optional<Money> perExecutionLimit() {
        return Optional.ofNullable(perExecutionLimit);
    }

    @Override
    public String toString() {
        return "ScheduledPix[" + scheduleId + " " + amount + " " + recurrence
                + " from " + firstExecution + ", " + status + "]";
    }
}
