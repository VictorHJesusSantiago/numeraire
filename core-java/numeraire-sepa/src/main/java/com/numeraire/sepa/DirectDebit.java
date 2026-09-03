package com.numeraire.sepa;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.common.time.BusinessCalendar;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * One SEPA direct debit collection, from submission to whatever undoes it.
 *
 * <p>Two constraints come from the scheme rather than from arithmetic and both are enforced here:
 *
 * <ul>
 *   <li><b>Euro only.</b> SEPA settles in euro. A collection in another currency is not a SEPA
 *       direct debit at all, and building one is a category error rather than a validation failure.
 *   <li><b>The lead time is in business days on the TARGET2 calendar.</b> One business day for the
 *       core scheme since 2016. A file submitted on the Friday before Easter for a Tuesday
 *       collection has not left enough time, and counting calendar days says it has.
 * </ul>
 *
 * <p>The state machine is deliberately narrow: a collection is submitted, then settled or stopped
 * before settlement, and after settlement it can be undone exactly once. Allowing a second
 * R-transaction on an already-refunded collection is how a creditor ends up debited twice for one
 * mistake.
 */
public final class DirectDebit {

    /** The core scheme's lead time, in TARGET2 business days. */
    public static final int CORE_LEAD_BUSINESS_DAYS = 1;

    /** The business-to-business scheme's lead time. */
    public static final int B2B_LEAD_BUSINESS_DAYS = 1;

    private final String endToEndId;
    private final Mandate mandate;
    private final Money amount;
    private final LocalDate dueDate;
    private final SequenceType sequenceType;
    private final boolean businessToBusiness;

    private Status status = Status.SUBMITTED;
    private LocalDate settledOn;
    private RTransaction undoneBy;
    private LocalDate undoneOn;
    private String undoReason;

    public enum Status {
        /** Sent, not yet settled. */
        SUBMITTED,
        /** Stopped before any money moved. */
        STOPPED,
        /** The money moved. */
        SETTLED,
        /** The money moved and came back. */
        UNDONE
    }

    private DirectDebit(
            String endToEndId, Mandate mandate, Money amount, LocalDate dueDate,
            SequenceType sequenceType, boolean businessToBusiness) {
        this.endToEndId = endToEndId;
        this.mandate = mandate;
        this.amount = amount;
        this.dueDate = dueDate;
        this.sequenceType = sequenceType;
        this.businessToBusiness = businessToBusiness;
    }

    /**
     * Prepares a collection.
     *
     * @throws IllegalArgumentException if the amount is not in euro, or is not positive
     */
    public static DirectDebit of(
            String endToEndId, Mandate mandate, Money amount, LocalDate dueDate,
            SequenceType sequenceType) {
        return build(endToEndId, mandate, amount, dueDate, sequenceType, false);
    }

    /**
     * A business-to-business collection.
     *
     * <p>The B2B scheme has no refund at all: the debtor's bank verifies the mandate before
     * settling, and once settled the money is gone. That is why it is only available to companies
     * -- the consumer protection is removed, and a consumer cannot waive it.
     */
    public static DirectDebit businessToBusiness(
            String endToEndId, Mandate mandate, Money amount, LocalDate dueDate,
            SequenceType sequenceType) {
        return build(endToEndId, mandate, amount, dueDate, sequenceType, true);
    }

    private static DirectDebit build(
            String endToEndId, Mandate mandate, Money amount, LocalDate dueDate,
            SequenceType sequenceType, boolean businessToBusiness) {
        Objects.requireNonNull(endToEndId, "endToEndId");
        Objects.requireNonNull(mandate, "mandate");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(dueDate, "dueDate");
        Objects.requireNonNull(sequenceType, "sequenceType");

        if (!amount.currency().equals(Currencies.EUR)) {
            throw new IllegalArgumentException(
                    "SEPA settles in euro; " + amount.currency().code()
                            + " is not a SEPA direct debit at all");
        }
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("a collection is a positive amount: " + amount);
        }
        return new DirectDebit(endToEndId, mandate, amount, dueDate, sequenceType,
                businessToBusiness);
    }

    // ------------------------------------------------------------------ timing

    /**
     * The latest date the file can be submitted for this collection.
     *
     * <p>Business days on the TARGET2 calendar, because that is what the scheme settles on.
     * Counting calendar days over Easter says a Friday submission makes a Tuesday collection, and
     * it does not.
     */
    public LocalDate latestSubmission(BusinessCalendar target2) {
        int lead = businessToBusiness ? B2B_LEAD_BUSINESS_DAYS : CORE_LEAD_BUSINESS_DAYS;
        return target2.shift(target2.preceding(dueDate), -lead);
    }

    public boolean submittedInTime(LocalDate submittedOn, BusinessCalendar target2) {
        return !submittedOn.isAfter(latestSubmission(target2));
    }

    /** The date the debtor must have been notified by. */
    public LocalDate latestPrenotification() {
        return dueDate.minusDays(mandate.prenotificationDays());
    }

    // ------------------------------------------------------------------ the lifecycle

    public void settle(LocalDate on) {
        if (status != Status.SUBMITTED) {
            throw new IllegalStateException("a collection in " + status + " cannot settle");
        }
        this.status = Status.SETTLED;
        this.settledOn = on;
        mandate.recordCollection(on, sequenceType);
    }

    /** Stops the collection before settlement. */
    public void stop(RTransaction reason, LocalDate on, String explanation) {
        if (reason.timing() != RTransaction.Timing.BEFORE_SETTLEMENT) {
            throw new IllegalArgumentException(
                    reason + " happens after settlement and cannot stop a collection");
        }
        if (status != Status.SUBMITTED) {
            throw new IllegalStateException("a collection in " + status + " cannot be stopped");
        }
        this.status = Status.STOPPED;
        this.undoneBy = reason;
        this.undoneOn = on;
        this.undoReason = explanation;
    }

    /**
     * Undoes a settled collection.
     *
     * <p>Once only. A second R-transaction on an already-undone collection is how a creditor ends
     * up debited twice for one mistake.
     *
     * @throws IllegalStateException if the collection has not settled, is already undone, or the
     *     window has closed
     */
    public void undo(RTransaction reason, LocalDate on, boolean unauthorised, String explanation) {
        if (reason.timing() != RTransaction.Timing.AFTER_SETTLEMENT) {
            throw new IllegalArgumentException(
                    reason + " happens before settlement and cannot undo a settled collection");
        }
        if (status == Status.UNDONE) {
            throw new IllegalStateException("this collection was already undone by " + undoneBy
                    + " on " + undoneOn + "; a second one would debit the creditor twice");
        }
        if (status != Status.SETTLED) {
            throw new IllegalStateException("a collection in " + status + " has not settled");
        }
        if (businessToBusiness && reason == RTransaction.REFUND) {
            throw new IllegalStateException(
                    "the B2B scheme has no refund: the debtor's bank verified the mandate before "
                            + "settling, and once settled the money is gone");
        }
        if (!reason.isAvailableOn(settledOn, on, unauthorised)) {
            throw new IllegalStateException(reason + " was available until "
                    + reason.deadline(settledOn, unauthorised) + " and this is " + on);
        }

        this.status = Status.UNDONE;
        this.undoneBy = reason;
        this.undoneOn = on;
        this.undoReason = explanation;
    }

    // ------------------------------------------------------------------ reading

    public String endToEndId() {
        return endToEndId;
    }

    public Mandate mandate() {
        return mandate;
    }

    public Money amount() {
        return amount;
    }

    public LocalDate dueDate() {
        return dueDate;
    }

    public SequenceType sequenceType() {
        return sequenceType;
    }

    public Status status() {
        return status;
    }

    public boolean isBusinessToBusiness() {
        return businessToBusiness;
    }

    public Optional<LocalDate> settledOn() {
        return Optional.ofNullable(settledOn);
    }

    public Optional<RTransaction> undoneBy() {
        return Optional.ofNullable(undoneBy);
    }

    public Optional<String> undoReason() {
        return Optional.ofNullable(undoReason);
    }

    /** Whether the creditor keeps the money. */
    public boolean isComplete() {
        return status == Status.SETTLED;
    }

    /**
     * The last date the debtor can still demand the money back.
     *
     * <p>Empty before settlement and for a B2B collection, which has no refund at all. This is the
     * date a creditor's cash is genuinely theirs, and it is eight weeks after the debit rather than
     * the debit date -- which is why direct debit revenue cannot be recognised immediately.
     */
    public Optional<LocalDate> fundsFinalOn() {
        if (settledOn == null) {
            return Optional.empty();
        }
        if (businessToBusiness) {
            return Optional.of(settledOn.plusDays(RTransaction.RETURN.windowDays()));
        }
        return Optional.of(settledOn.plusDays(RTransaction.REFUND_DAYS));
    }

    @Override
    public String toString() {
        return "DirectDebit[" + endToEndId + " " + amount + " due " + dueDate
                + " " + sequenceType + ", " + status
                + (undoneBy == null ? "" : " by " + undoneBy) + "]";
    }
}
