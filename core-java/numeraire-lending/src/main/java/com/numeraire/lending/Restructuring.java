package com.numeraire.lending;

import com.numeraire.common.money.Money;
import com.numeraire.regulatory.ExpectedCreditLoss;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Restructuring a loan the borrower cannot pay, and writing off the one they never will.
 *
 * <p>A restructuring gives a struggling borrower easier terms -- a longer term, a lower rate, a
 * payment holiday -- and the accounting question it raises is the one banks have historically
 * answered badly: <b>is the loan now performing?</b>
 *
 * <p>The tempting answer is yes. The borrower is up to date under the new terms, the arrears are
 * gone, and the provision can be released. That is how a portfolio of distressed loans reports as
 * healthy: restructure, reset the clock, book the release, and repeat when it fails again. It has a
 * name -- extend and pretend -- and it is the mechanism by which the losses in a downturn surface
 * years after the downturn.
 *
 * <p>So the rules are deliberately unkind to the restructured loan:
 *
 * <ol>
 *   <li><b>A restructuring granted because of financial difficulty is forbearance</b>, and a
 *       forborne loan does not return to stage 1 on the day it is granted. It serves a probation of
 *       two years, and a single missed payment during it restarts the clock.
 *   <li><b>A second restructuring within the probation makes it credit-impaired</b>, whatever the
 *       payment record. Two rescues in two years is a borrower who cannot pay, and the concession
 *       is the evidence.
 *   <li><b>Restructuring does not release the provision.</b> The exposure changed; the borrower's
 *       ability to pay did not, and that is what the provision is against.
 * </ol>
 *
 * <p>A write-off is the other end: the bank stops carrying the asset. It is an accounting act and
 * <b>not a forgiveness</b> -- the debt survives, collection may continue, and a recovery afterwards
 * is income rather than a reversal. Treating a write-off as cancellation loses the bank its claim.
 */
public final class Restructuring {

    /** How long a forborne loan serves before it can be treated as performing again. */
    public static final int PROBATION_MONTHS = 24;

    /** After this long past due with no prospect of recovery, the asset is written off. */
    public static final int WRITE_OFF_DAYS = 360;

    private final Money originalBalance;
    private final LocalDate originalMaturity;
    private final List<Event> events = new ArrayList<>();

    private LocalDate lastRestructuring;
    private boolean writtenOff;
    private LocalDate writtenOffOn;
    private Money recovered;

    /** Something that happened to the loan. */
    public record Event(LocalDate on, Kind kind, String detail) {

        public enum Kind {
            RESTRUCTURED,
            MISSED_PAYMENT_IN_PROBATION,
            WRITTEN_OFF,
            RECOVERED
        }
    }

    /** Why the terms were changed, which decides whether it is forbearance. */
    public enum Reason {
        /**
         * The borrower cannot pay on the current terms.
         *
         * <p>This is forbearance, and it carries the probation.
         */
        FINANCIAL_DIFFICULTY(true),

        /**
         * A commercial renegotiation with a borrower who could have paid.
         *
         * <p>Refinancing at a better rate to keep a good customer is not forbearance and carries
         * no probation. Classifying forbearance as commercial to avoid the probation is the
         * misuse this distinction exists to make visible.
         */
        COMMERCIAL(false);

        private final boolean forbearance;

        Reason(boolean forbearance) {
            this.forbearance = forbearance;
        }

        public boolean isForbearance() {
            return forbearance;
        }
    }

    public Restructuring(Money originalBalance, LocalDate originalMaturity) {
        this.originalBalance = Objects.requireNonNull(originalBalance, "originalBalance");
        this.originalMaturity = Objects.requireNonNull(originalMaturity, "originalMaturity");
        this.recovered = Money.zero(originalBalance.currency());
    }

    /**
     * Grants a restructuring.
     *
     * @return whether the loan is now in forbearance and serving probation
     */
    public boolean restructure(LocalDate on, Reason reason, String detail) {
        if (writtenOff) {
            throw new IllegalStateException(
                    "a written-off loan is not restructured; the debt survives and is collected");
        }
        events.add(new Event(on, Event.Kind.RESTRUCTURED, reason + ": " + detail));
        if (reason.isForbearance()) {
            this.lastRestructuring = on;
            return true;
        }
        return false;
    }

    /** A payment missed while the loan was serving probation. It restarts the clock. */
    public void missedPaymentInProbation(LocalDate on) {
        if (lastRestructuring == null) {
            throw new IllegalStateException("this loan is not in probation");
        }
        events.add(new Event(on, Event.Kind.MISSED_PAYMENT_IN_PROBATION, "probation restarted"));
        this.lastRestructuring = on;
    }

    /** How many times the loan has been restructured for difficulty. */
    public int forbearanceCount() {
        return (int) events.stream()
                .filter(event -> event.kind() == Event.Kind.RESTRUCTURED
                        && event.detail().startsWith("FINANCIAL_DIFFICULTY"))
                .count();
    }

    /** Whether the loan is still serving its probation. */
    public boolean isInProbation(LocalDate on) {
        return lastRestructuring != null
                && ChronoUnit.MONTHS.between(lastRestructuring, on) < PROBATION_MONTHS;
    }

    public Optional<LocalDate> probationEnds() {
        return Optional.ofNullable(lastRestructuring).map(at -> at.plusMonths(PROBATION_MONTHS));
    }

    /**
     * Where the loan sits under IFRS 9 after the restructuring.
     *
     * <p>Not stage 1 on the day it is granted, and impaired if it has been rescued twice. Extend
     * and pretend is what the alternative is called.
     */
    public ExpectedCreditLoss.Stage stage(LocalDate on) {
        if (writtenOff) {
            return ExpectedCreditLoss.Stage.IMPAIRED;
        }
        if (secondRestructuringWithinProbation()) {
            // Two rescues in two years is a borrower who cannot pay, and the concession is the
            // evidence.
            return ExpectedCreditLoss.Stage.IMPAIRED;
        }
        if (isInProbation(on)) {
            return ExpectedCreditLoss.Stage.UNDERPERFORMING;
        }
        return ExpectedCreditLoss.Stage.PERFORMING;
    }

    private boolean secondRestructuringWithinProbation() {
        List<Event> forbearances = events.stream()
                .filter(event -> event.kind() == Event.Kind.RESTRUCTURED
                        && event.detail().startsWith("FINANCIAL_DIFFICULTY"))
                .toList();

        for (int i = 1; i < forbearances.size(); i++) {
            LocalDate previous = forbearances.get(i - 1).on();
            LocalDate current = forbearances.get(i).on();
            if (ChronoUnit.MONTHS.between(previous, current) < PROBATION_MONTHS) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether restructuring releases the provision.
     *
     * <p>It does not. The exposure changed; the borrower's ability to pay did not, and that is what
     * the provision is against.
     */
    public boolean releasesProvision() {
        return false;
    }

    // ------------------------------------------------------------------ write-off

    /**
     * The bank stops carrying the asset.
     *
     * <p>An accounting act, not a forgiveness. The debt survives, collection may continue, and a
     * recovery afterwards is income rather than a reversal. Treating a write-off as cancellation
     * loses the bank its claim.
     */
    public void writeOff(LocalDate on, long daysPastDue) {
        if (writtenOff) {
            throw new IllegalStateException("already written off");
        }
        if (daysPastDue < WRITE_OFF_DAYS) {
            throw new IllegalStateException("a write-off follows " + WRITE_OFF_DAYS
                    + " days past due with no prospect of recovery; this loan is " + daysPastDue
                    + " days down");
        }
        this.writtenOff = true;
        this.writtenOffOn = on;
        events.add(new Event(on, Event.Kind.WRITTEN_OFF, daysPastDue + " days past due"));
    }

    /**
     * Money recovered after a write-off.
     *
     * <p>Income, not a reversal of the write-off. The asset is gone from the balance sheet and what
     * comes in afterwards is a gain in the period it arrives.
     */
    public void recover(LocalDate on, Money amount) {
        if (!writtenOff) {
            throw new IllegalStateException("a payment on a live loan is a payment, not a recovery");
        }
        this.recovered = recovered.plus(amount);
        events.add(new Event(on, Event.Kind.RECOVERED, amount.toString()));
    }

    /** Whether the debt still exists. It does: a write-off is not a forgiveness. */
    public boolean debtSurvivesWriteOff() {
        return true;
    }

    public boolean isWrittenOff() {
        return writtenOff;
    }

    public Optional<LocalDate> writtenOffOn() {
        return Optional.ofNullable(writtenOffOn);
    }

    public Money recoveredAmount() {
        return recovered;
    }

    /** What the write-off cost, net of anything recovered since. */
    public Money netLoss() {
        return originalBalance.minus(recovered);
    }

    public Money originalBalance() {
        return originalBalance;
    }

    public LocalDate originalMaturity() {
        return originalMaturity;
    }

    public List<Event> events() {
        return List.copyOf(events);
    }

    @Override
    public String toString() {
        return "Restructuring[" + originalBalance + ", " + forbearanceCount()
                + " forbearance(s)" + (writtenOff ? ", written off " + writtenOffOn : "") + "]";
    }
}
