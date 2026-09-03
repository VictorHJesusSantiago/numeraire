package com.numeraire.sepa;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * The R-transactions: the five ways a SEPA direct debit goes backwards.
 *
 * <p>They are routinely collapsed into "the payment failed", and they are five different events
 * with different initiators, different windows and different consequences. Which one applies
 * decides who bears the loss and whether the creditor may try again, so getting it wrong is not a
 * reporting inaccuracy -- it is money.
 *
 * <pre>
 *   before settlement                          after settlement
 *   ----------------                           ----------------
 *   REJECT     the bank or the scheme           RETURN    the debtor's bank, 5 business days
 *   REFUSAL    the debtor, in advance           REFUND    the debtor, 8 weeks or 13 months
 *   REVOCATION the creditor, before submission  REVERSAL  the creditor, 5 business days
 * </pre>
 *
 * <p><b>The eight-week refund is the one that shapes the product.</b> Within eight weeks of the
 * debit, a debtor can demand their money back with no reason given and no right of appeal -- the
 * creditor is debited and has to pursue the customer separately. That is why direct debit is used
 * for utilities and subscriptions and almost never for anything a customer might dispute: the
 * scheme hands the debtor an unconditional undo.
 *
 * <p>The thirteen-month window is different in kind. It applies where there was no valid mandate at
 * all, and the burden falls on the creditor to produce one. A creditor who cannot -- because the
 * mandate reference was regenerated in a migration, typically -- loses.
 */
public enum RTransaction {

    /**
     * Rejected before settlement, by the debtor's bank or the clearing mechanism.
     *
     * <p>Technical: a closed account, a malformed message, a failed mandate check. No money has
     * moved, so nothing has to be given back -- the collection simply did not happen.
     */
    REJECT(Initiator.DEBTOR_BANK, Timing.BEFORE_SETTLEMENT, 0, false),

    /**
     * Refused before settlement, by the debtor.
     *
     * <p>The debtor saw the pre-notification and told their bank not to pay this one. It is the
     * cheapest outcome for everybody, which is the argument for pre-notifying properly: a debtor
     * given fourteen days can refuse, and a debtor surprised by a debit refunds instead.
     */
    REFUSAL(Initiator.DEBTOR, Timing.BEFORE_SETTLEMENT, 0, false),

    /**
     * Revoked before submission, by the creditor.
     *
     * <p>The creditor changed its mind before the file reached the clearing. Entirely within the
     * creditor's own systems, and the only R-transaction that costs nothing.
     */
    REVOCATION(Initiator.CREDITOR, Timing.BEFORE_SETTLEMENT, 0, false),

    /**
     * Returned after settlement, by the debtor's bank, within five business days.
     *
     * <p>The bank settled and then found a reason it should not have -- insufficient funds
     * discovered late, an account closed between the mandate check and the debit. The money goes
     * back and the creditor is debited.
     */
    RETURN(Initiator.DEBTOR_BANK, Timing.AFTER_SETTLEMENT, 5, true),

    /**
     * Refunded after settlement, at the debtor's demand.
     *
     * <p>Eight weeks with no reason required. Thirteen months where the debtor claims there was no
     * mandate, and then the creditor must produce one.
     */
    REFUND(Initiator.DEBTOR, Timing.AFTER_SETTLEMENT, 56, true),

    /**
     * Reversed after settlement, by the creditor.
     *
     * <p>The creditor collected something it should not have and says so first. Five business days,
     * and it is the honest option -- a creditor that waits for the debtor to notice gets a refund
     * instead, which counts against it in the scheme's own statistics.
     */
    REVERSAL(Initiator.CREDITOR, Timing.AFTER_SETTLEMENT, 5, true);

    /** Who can start it. */
    public enum Initiator {
        DEBTOR, DEBTOR_BANK, CREDITOR
    }

    /** Whether it happens before or after the money moves. */
    public enum Timing {
        BEFORE_SETTLEMENT, AFTER_SETTLEMENT
    }

    /** The window for an unauthorised refund: thirteen months. */
    public static final int UNAUTHORISED_REFUND_DAYS = 395;

    /** The no-questions-asked refund window: eight weeks. */
    public static final int REFUND_DAYS = 56;

    private final Initiator initiator;
    private final Timing timing;
    private final int windowDays;
    private final boolean movesMoneyBack;

    RTransaction(Initiator initiator, Timing timing, int windowDays, boolean movesMoneyBack) {
        this.initiator = initiator;
        this.timing = timing;
        this.windowDays = windowDays;
        this.movesMoneyBack = movesMoneyBack;
    }

    public Initiator initiator() {
        return initiator;
    }

    public Timing timing() {
        return timing;
    }

    /** The window in days from settlement. Zero for the ones that happen before it. */
    public int windowDays() {
        return windowDays;
    }

    /**
     * Whether the creditor is debited.
     *
     * <p>False before settlement -- no money moved, so none comes back. True after, and that is the
     * difference that matters to a creditor's cash position: a rejection costs a fee, a refund
     * costs the amount.
     */
    public boolean movesMoneyBack() {
        return movesMoneyBack;
    }

    /** Whether the creditor may simply submit the collection again. */
    public boolean allowsResubmission() {
        // A refusal or a refund is the debtor saying no. Resubmitting is what gets a creditor
        // removed from the scheme.
        return this == REJECT || this == REVOCATION;
    }

    /**
     * Whether this R-transaction is still available on the given date.
     *
     * @param settlementDate when the debit settled
     * @param on the date the R-transaction is being attempted
     * @param unauthorised whether the debtor claims there was no valid mandate
     */
    public boolean isAvailableOn(LocalDate settlementDate, LocalDate on, boolean unauthorised) {
        if (timing == Timing.BEFORE_SETTLEMENT) {
            return on.isBefore(settlementDate);
        }
        long elapsed = ChronoUnit.DAYS.between(settlementDate, on);
        if (elapsed < 0) {
            return false;
        }
        if (this == REFUND && unauthorised) {
            return elapsed <= UNAUTHORISED_REFUND_DAYS;
        }
        return elapsed <= windowDays;
    }

    /** The last date this R-transaction can be used. */
    public LocalDate deadline(LocalDate settlementDate, boolean unauthorised) {
        if (timing == Timing.BEFORE_SETTLEMENT) {
            return settlementDate.minusDays(1);
        }
        if (this == REFUND && unauthorised) {
            return settlementDate.plusDays(UNAUTHORISED_REFUND_DAYS);
        }
        return settlementDate.plusDays(windowDays);
    }

    /**
     * Whether the creditor has to produce the mandate to contest it.
     *
     * <p>Only for the unauthorised refund, and it is the reason a stable mandate reference matters:
     * a creditor who cannot produce the mandate the debit was taken under loses.
     */
    public boolean requiresMandateEvidence(boolean unauthorised) {
        return this == REFUND && unauthorised;
    }
}
