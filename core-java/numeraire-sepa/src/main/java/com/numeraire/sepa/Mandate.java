package com.numeraire.sepa;

import com.numeraire.common.document.Iban;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;

/**
 * A SEPA direct debit mandate: the debtor's standing authority for a creditor to take money.
 *
 * <p>It is the only thing that makes a direct debit lawful, and the whole scheme is built on the
 * asymmetry it creates. The creditor initiates and the debtor's money leaves without the debtor
 * doing anything, so the protections all sit on the debtor's side -- and they are unusually strong:
 * an eight-week refund for the asking, and thirteen months where the debtor can claim there was no
 * mandate at all.
 *
 * <p>Three rules decide whether a collection can be made, and each is a real cause of failure:
 *
 * <ol>
 *   <li><b>A mandate expires after 36 months without a collection.</b> Not on a stated date -- on
 *       inactivity. A creditor who bills annually and skips a year has a dead mandate and has to
 *       have a new one signed, and this is discovered when the collection is rejected.
 *   <li><b>The sequence type must match the mandate's history.</b> FRST once, RCUR thereafter.
 *   <li><b>The debtor must be pre-notified.</b> Fourteen calendar days before the due date unless
 *       another period was agreed -- and the agreement has to be in the mandate, not assumed.
 * </ol>
 *
 * <p>The unique mandate reference is the creditor's own and must stay stable for the life of the
 * mandate. Regenerating it -- because a database was migrated, typically -- makes every subsequent
 * collection look like a new mandate to the debtor's bank, and the eight-week clock restarts on
 * each one.
 */
public final class Mandate {

    /** A mandate dies after this long with no collection. */
    public static final int DORMANCY_MONTHS = 36;

    /** The default pre-notification period, in calendar days. */
    public static final int DEFAULT_PRENOTIFICATION_DAYS = 14;

    private final String uniqueReference;
    private final String creditorIdentifier;
    private final String debtorName;
    private final Iban debtorAccount;
    private final LocalDate signedOn;
    private final boolean oneOff;
    private final int prenotificationDays;

    private LocalDate lastCollection;
    private boolean cancelled;
    private LocalDate cancelledOn;

    private Mandate(Builder builder) {
        this.uniqueReference = builder.uniqueReference;
        this.creditorIdentifier = builder.creditorIdentifier;
        this.debtorName = builder.debtorName;
        this.debtorAccount = builder.debtorAccount;
        this.signedOn = builder.signedOn;
        this.oneOff = builder.oneOff;
        this.prenotificationDays = builder.prenotificationDays;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String uniqueReference;
        private String creditorIdentifier;
        private String debtorName;
        private Iban debtorAccount;
        private LocalDate signedOn;
        private boolean oneOff;
        private int prenotificationDays = DEFAULT_PRENOTIFICATION_DAYS;

        /** The creditor's own reference. It must never change for the life of the mandate. */
        public Builder reference(String uniqueReference) {
            if (uniqueReference.length() > 35) {
                throw new IllegalArgumentException(
                        "a unique mandate reference is at most 35 characters: " + uniqueReference);
            }
            this.uniqueReference = uniqueReference;
            return this;
        }

        public Builder creditorIdentifier(String creditorIdentifier) {
            this.creditorIdentifier = creditorIdentifier;
            return this;
        }

        public Builder debtor(String name, Iban account) {
            this.debtorName = name;
            this.debtorAccount = account;
            return this;
        }

        public Builder signedOn(LocalDate signedOn) {
            this.signedOn = signedOn;
            return this;
        }

        /** A mandate good for exactly one collection. */
        public Builder oneOff() {
            this.oneOff = true;
            return this;
        }

        /** A pre-notification period other than the default fourteen days. */
        public Builder prenotification(int days) {
            if (days < 0) {
                throw new IllegalArgumentException("a pre-notification period is not negative");
            }
            this.prenotificationDays = days;
            return this;
        }

        public Mandate build() {
            Objects.requireNonNull(uniqueReference, "uniqueReference");
            Objects.requireNonNull(creditorIdentifier, "creditorIdentifier");
            Objects.requireNonNull(debtorName, "debtorName");
            Objects.requireNonNull(debtorAccount, "debtorAccount");
            Objects.requireNonNull(signedOn, "signedOn");
            return new Mandate(this);
        }
    }

    // ------------------------------------------------------------------ state

    public String uniqueReference() {
        return uniqueReference;
    }

    public String creditorIdentifier() {
        return creditorIdentifier;
    }

    public String debtorName() {
        return debtorName;
    }

    public Iban debtorAccount() {
        return debtorAccount;
    }

    public LocalDate signedOn() {
        return signedOn;
    }

    public boolean isOneOff() {
        return oneOff;
    }

    public int prenotificationDays() {
        return prenotificationDays;
    }

    public Optional<LocalDate> lastCollection() {
        return Optional.ofNullable(lastCollection);
    }

    public boolean everCollected() {
        return lastCollection != null;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public Optional<LocalDate> cancelledOn() {
        return Optional.ofNullable(cancelledOn);
    }

    /**
     * The date after which the mandate lapses through inactivity.
     *
     * <p>Measured from the last collection, or from signature if there has never been one. Thirty-
     * six months, and it is not extended by anything other than a collection: sending a
     * pre-notification does not keep a mandate alive.
     */
    public LocalDate dormantAfter() {
        LocalDate from = lastCollection == null ? signedOn : lastCollection;
        return from.plusMonths(DORMANCY_MONTHS);
    }

    public boolean isDormantOn(LocalDate date) {
        return date.isAfter(dormantAfter());
    }

    /** Cancels the mandate. A cancelled mandate is never revived; a new one is signed. */
    public void cancel(LocalDate on) {
        this.cancelled = true;
        this.cancelledOn = on;
    }

    /** Records that a collection was made, which is what keeps the mandate alive. */
    public void recordCollection(LocalDate on, SequenceType sequenceType) {
        this.lastCollection = on;
        if (sequenceType == SequenceType.OOFF || sequenceType == SequenceType.FNAL) {
            // Both consume the mandate. A second collection is not a sequencing error to correct --
            // there is no mandate left to correct it against.
            cancel(on);
        }
    }

    /** The sequence type the next collection should carry. */
    public SequenceType nextSequenceType() {
        if (oneOff) {
            return SequenceType.OOFF;
        }
        return SequenceType.next(everCollected());
    }

    // ------------------------------------------------------------------ the decision

    /**
     * Whether a collection may be made on the given date, and why not when it may not.
     *
     * <p>Every condition is checked rather than the first failing one returned, because a creditor
     * fixing one problem and resubmitting into another is two rejections and two fees.
     */
    public CollectionDecision mayCollect(
            LocalDate dueDate, SequenceType sequenceType, LocalDate notifiedOn) {
        java.util.List<String> problems = new java.util.ArrayList<>();

        if (cancelled) {
            problems.add("the mandate was cancelled on " + cancelledOn
                    + " and cannot be revived; a new one has to be signed");
        }
        if (dueDate.isBefore(signedOn)) {
            problems.add("the due date " + dueDate + " precedes the mandate's signature on "
                    + signedOn);
        }
        if (isDormantOn(dueDate)) {
            problems.add("the mandate lapsed on " + dormantAfter()
                    + " after " + DORMANCY_MONTHS + " months without a collection");
        }
        if (sequenceType.requiresUnusedMandate() && everCollected()) {
            problems.add(sequenceType + " is only valid on a mandate that has not been collected;"
                    + " this one was last collected on " + lastCollection);
        }
        if (sequenceType == SequenceType.RCUR && !everCollected()) {
            problems.add("RCUR on a mandate that has never been collected; the first is FRST");
        }
        if (oneOff && sequenceType != SequenceType.OOFF) {
            problems.add("a one-off mandate collects as OOFF, not " + sequenceType);
        }

        if (notifiedOn == null) {
            problems.add("the debtor was not pre-notified");
        } else {
            long days = ChronoUnit.DAYS.between(notifiedOn, dueDate);
            if (days < prenotificationDays) {
                problems.add("the debtor was notified " + days + " days before the due date and "
                        + prenotificationDays + " are required");
            }
        }

        return new CollectionDecision(problems.isEmpty(), java.util.List.copyOf(problems));
    }

    /** Whether a collection may be made, with every reason it may not. */
    public record CollectionDecision(boolean allowed, java.util.List<String> problems) {

        public boolean isRefused() {
            return !allowed;
        }

        /** @throws IllegalStateException listing every problem, when the collection is refused. */
        public void require() {
            if (!allowed) {
                throw new IllegalStateException(
                        "the collection is not permitted: " + String.join("; ", problems));
            }
        }
    }

    @Override
    public String toString() {
        return "Mandate[" + uniqueReference + " " + debtorName
                + (cancelled ? ", cancelled " + cancelledOn : ", dormant after " + dormantAfter())
                + "]";
    }
}
