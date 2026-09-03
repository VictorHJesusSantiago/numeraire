package com.numeraire.cards.issuing;

import com.numeraire.cards.Pan;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A card's life from issue to replacement, and the thing that breaks when it is replaced.
 *
 * <p>A card is not an account. The account persists; the card is a credential against it with its
 * own number, its own expiry and its own history of being blocked and unblocked. Conflating the two
 * is why some systems cannot answer "which card was this transaction on" after a replacement.
 *
 * <p><b>Replacement is the operation that hurts.</b> The account is the same and the number is new,
 * so every recurring payment set up against the old number stops working — the gym, the streaming
 * subscription, the insurance premium. The customer does not know which ones until they fail, and
 * they fail one at a time over the following month. That is what account updater services exist to
 * solve, and a bank without one hands the customer a list of things to go and fix.
 *
 * <p>Two replacement reasons behave differently and the difference is the whole point:
 *
 * <ul>
 *   <li><b>Expiry</b> — the number stays the same and only the expiry date and security code
 *       change. Recurring payments continue, because the merchant's stored number is still valid.
 *   <li><b>Loss, theft or compromise</b> — the number changes, and everything stored against it
 *       breaks. It has to: the point is that the old number must stop working.
 * </ul>
 */
public final class CardLifecycle {

    private final String cardId;
    private final String accountId;
    private Pan pan;
    private YearMonth expiry;
    private Status status = Status.ISSUED;
    private final List<String> history = new ArrayList<>();
    private String replacedBy;
    private String replaces;

    public enum Status {
        /** Produced and sent, not yet usable. */
        ISSUED,
        /** The cardholder activated it. */
        ACTIVE,
        /** Temporarily stopped, by the customer or the bank. Reversible. */
        BLOCKED,
        /** Past its expiry date. */
        EXPIRED,
        /** Replaced by another card. */
        REPLACED,
        /** Ended. Not reversible. */
        CANCELLED
    }

    /** Why a card is being replaced, which decides whether the number changes. */
    public enum ReplacementReason {
        /** The card reached its expiry. The number stays. */
        EXPIRY(false),
        /** Lost, stolen or compromised. The number changes and must. */
        LOSS(true),
        THEFT(true),
        COMPROMISE(true),
        /** The customer asked, for a name change or a damaged card. */
        CUSTOMER_REQUEST(false),
        /** The card was damaged. */
        DAMAGE(false);

        private final boolean changesNumber;

        ReplacementReason(boolean changesNumber) {
            this.changesNumber = changesNumber;
        }

        /**
         * Whether the replacement gets a new number.
         *
         * <p>It must for a compromise: the point is that the old number stops working. It must not
         * for an expiry, or every recurring payment the customer has set up breaks for no reason.
         */
        public boolean changesNumber() {
            return changesNumber;
        }

        /** Whether recurring payments stored against the old number survive. */
        public boolean preservesStoredCredentials() {
            return !changesNumber;
        }
    }

    public CardLifecycle(String cardId, String accountId, Pan pan, YearMonth expiry) {
        this.cardId = Objects.requireNonNull(cardId, "cardId");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.pan = Objects.requireNonNull(pan, "pan");
        this.expiry = Objects.requireNonNull(expiry, "expiry");
        history.add("issued " + pan.masked() + " expiring " + expiry);
    }

    /**
     * The cardholder activates it.
     *
     * <p>A card in the post is a card someone else may be holding, which is why it does nothing
     * until the person it was sent to says they have it.
     */
    public void activate(LocalDate on) {
        if (status != Status.ISSUED) {
            throw new IllegalStateException("a card in " + status + " cannot be activated");
        }
        status = Status.ACTIVE;
        history.add(on + " activated");
    }

    /** Stopped, reversibly. */
    public void block(LocalDate on, String reason) {
        if (status != Status.ACTIVE) {
            throw new IllegalStateException("a card in " + status + " cannot be blocked");
        }
        status = Status.BLOCKED;
        history.add(on + " blocked: " + reason);
    }

    public void unblock(LocalDate on) {
        if (status != Status.BLOCKED) {
            throw new IllegalStateException("a card in " + status + " cannot be unblocked");
        }
        status = Status.ACTIVE;
        history.add(on + " unblocked");
    }

    /** Ends the card. Not reversible: a cancelled card is replaced, not revived. */
    public void cancel(LocalDate on, String reason) {
        if (status == Status.CANCELLED) {
            throw new IllegalStateException("already cancelled");
        }
        status = Status.CANCELLED;
        history.add(on + " cancelled: " + reason);
    }

    /**
     * Issues a replacement, and says what it costs the customer.
     *
     * <p>The result carries whether stored credentials survive, because that is the question the
     * customer actually has and the one a bank most often fails to answer at the moment of asking.
     */
    public Replacement replaceWith(
            String newCardId, Pan newPan, YearMonth newExpiry, ReplacementReason reason,
            LocalDate on) {
        if (status == Status.REPLACED || status == Status.CANCELLED) {
            throw new IllegalStateException("this card is already " + status);
        }
        if (reason.changesNumber() && newPan.equals(pan)) {
            // The point of replacing a compromised card is that the old number stops working.
            throw new IllegalArgumentException(
                    "a replacement for " + reason + " must carry a new number; reusing the old one"
                            + " leaves the compromised credential working");
        }
        if (!reason.changesNumber() && !newPan.equals(pan)) {
            // Changing the number on an expiry renewal breaks every recurring payment for nothing.
            throw new IllegalArgumentException(
                    "a replacement for " + reason + " keeps the number; changing it breaks every"
                            + " recurring payment the customer has set up, for no benefit");
        }

        CardLifecycle replacement = new CardLifecycle(newCardId, accountId, newPan, newExpiry);
        replacement.replaces = cardId;
        this.replacedBy = newCardId;
        this.status = Status.REPLACED;
        history.add(on + " replaced by " + newCardId + " (" + reason + ")");

        return new Replacement(replacement, reason,
                reason.preservesStoredCredentials(),
                reason.preservesStoredCredentials()
                        ? "recurring payments continue: the stored number is still valid"
                        : "every recurring payment stored against the old number will fail, one at"
                                + " a time, over the following month");
    }

    /** A replacement and what it means for the customer's standing payments. */
    public record Replacement(
            CardLifecycle card,
            ReplacementReason reason,
            boolean storedCredentialsSurvive,
            String consequence) {
    }

    /** Whether the card can be used right now. */
    public boolean isUsableOn(LocalDate date) {
        if (status != Status.ACTIVE) {
            return false;
        }
        return !YearMonth.from(date).isAfter(expiry);
    }

    /**
     * Marks the card expired.
     *
     * <p>A card is usable through the last day of its expiry month, not until the first. Cutting it
     * off a month early is a common and irritating error.
     */
    public void expire(LocalDate on) {
        if (!YearMonth.from(on).isAfter(expiry)) {
            throw new IllegalStateException("the card is valid through the end of " + expiry);
        }
        if (status == Status.ACTIVE || status == Status.BLOCKED || status == Status.ISSUED) {
            status = Status.EXPIRED;
            history.add(on + " expired");
        }
    }

    public String cardId() {
        return cardId;
    }

    public String accountId() {
        return accountId;
    }

    public Pan pan() {
        return pan;
    }

    public YearMonth expiry() {
        return expiry;
    }

    public Status status() {
        return status;
    }

    public Optional<String> replacedBy() {
        return Optional.ofNullable(replacedBy);
    }

    public Optional<String> replaces() {
        return Optional.ofNullable(replaces);
    }

    public List<String> history() {
        return List.copyOf(history);
    }

    @Override
    public String toString() {
        return "Card[" + cardId + " " + pan.masked() + " " + status + " to " + expiry + "]";
    }
}
