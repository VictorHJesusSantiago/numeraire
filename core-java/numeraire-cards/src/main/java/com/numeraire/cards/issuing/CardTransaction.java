package com.numeraire.cards.issuing;

import com.numeraire.common.money.Money;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A card transaction as three separate events, because that is what it is.
 *
 * <p>Collapsing them is the commonest structural mistake in a card system, and it produces bugs
 * that look unrelated to each other:
 *
 * <ol>
 *   <li><b>Authorisation</b> reserves money. Nothing has moved. The cardholder's available balance
 *       falls and their ledger balance does not, and the reservation expires on its own if nobody
 *       claims it.
 *   <li><b>Clearing</b> is the merchant claiming it. Now the ledger moves, and <b>the amount can
 *       differ from the authorisation</b> -- a restaurant adds a tip, a fuel pump authorised a
 *       hundred and charges forty, a hotel extends a stay.
 *   <li><b>Settlement</b> is money moving between the banks, net, the next day. It is the issuer's
 *       cash flow and has nothing to do with the cardholder's balance.
 * </ol>
 *
 * <p>A system with one event has to choose which of the three to model, and every choice breaks
 * something: modelling only authorisation means the ledger never moves; only clearing means the
 * available balance is wrong for two days; only settlement means the customer sees nothing until
 * the money leaves the bank.
 *
 * <p><b>The tolerance is a real rule, not a nicety.</b> A clearing above the authorised amount is
 * accepted up to twenty percent for restaurants -- the tip -- and refused outright elsewhere. A
 * system that accepts any amount lets a merchant charge whatever it likes against an authorisation
 * for a coffee.
 */
public final class CardTransaction {

    /** How far above the authorisation a restaurant may clear, for the tip. */
    public static final java.math.BigDecimal TIP_TOLERANCE = new java.math.BigDecimal("0.20");

    /** How long an authorisation holds before it expires unclaimed. */
    public static final int AUTHORISATION_DAYS = 7;

    private final String authorisationCode;
    private final Money originalAuthorisedAmount;
    private Money authorisedAmount;
    private final Instant authorisedAt;
    private final boolean tipAllowed;

    private Money clearedAmount;
    private Instant clearedAt;
    private Instant settledAt;
    private Money settledNet;
    private Money interchange;
    private State state = State.AUTHORISED;
    private final List<String> history = new ArrayList<>();

    public enum State {
        /** Money reserved, nothing moved. */
        AUTHORISED,
        /** The merchant claimed it; the ledger has moved. */
        CLEARED,
        /** Money moved between the banks. */
        SETTLED,
        /** The authorisation was reversed before clearing. */
        REVERSED,
        /** Nobody claimed it within the window. */
        EXPIRED
    }

    public CardTransaction(
            String authorisationCode, Money authorisedAmount, Instant authorisedAt,
            boolean tipAllowed) {
        this.authorisationCode = Objects.requireNonNull(authorisationCode, "authorisationCode");
        this.authorisedAmount = Objects.requireNonNull(authorisedAmount, "authorisedAmount");
        this.originalAuthorisedAmount = authorisedAmount;
        this.authorisedAt = Objects.requireNonNull(authorisedAt, "authorisedAt");
        this.tipAllowed = tipAllowed;
        if (!authorisedAmount.isPositive()) {
            throw new IllegalArgumentException("an authorisation is a positive amount");
        }
        history.add(authorisedAt + " authorised " + authorisedAmount);
    }

    /** A card-present transaction at a restaurant, where a tip may be added at clearing. */
    public static CardTransaction restaurant(String code, Money amount, Instant at) {
        return new CardTransaction(code, amount, at, true);
    }

    public static CardTransaction ordinary(String code, Money amount, Instant at) {
        return new CardTransaction(code, amount, at, false);
    }

    // ------------------------------------------------------------------ authorisation

    /** What the cardholder's available balance is reduced by while the authorisation stands. */
    public Money heldAmount(Instant now) {
        if (state != State.AUTHORISED || isExpiredAt(now)) {
            return Money.zero(authorisedAmount.currency());
        }
        return authorisedAmount;
    }

    public boolean isExpiredAt(Instant now) {
        return state == State.AUTHORISED
                && ChronoUnit.DAYS.between(authorisedAt, now) > AUTHORISATION_DAYS;
    }

    /**
     * The merchant abandoned it, or the issuer reversed it.
     *
     * <p>The hold goes and no ledger entry is ever made. This is the outcome for a hotel
     * pre-authorisation that is never used.
     */
    public void reverse(Instant at, String reason) {
        requireState(State.AUTHORISED);
        this.state = State.REVERSED;
        history.add(at + " reversed: " + reason);
    }

    /** Nobody claimed it. */
    public void expire(Instant at) {
        requireState(State.AUTHORISED);
        if (!isExpiredAt(at)) {
            throw new IllegalStateException("the authorisation window has not closed");
        }
        this.state = State.EXPIRED;
        history.add(at + " expired unclaimed");
    }

    // ------------------------------------------------------------------ clearing

    /**
     * The merchant claims the money. This is where the ledger moves.
     *
     * @throws IllegalStateException if the amount exceeds what the tolerance allows
     */
    public void clear(Instant at, Money amount) {
        requireState(State.AUTHORISED);
        if (isExpiredAt(at)) {
            throw new IllegalStateException(
                    "the authorisation expired on " + authorisedAt.plus(
                            AUTHORISATION_DAYS, ChronoUnit.DAYS));
        }
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("a clearing is a positive amount");
        }

        Money ceiling = tipAllowed
                ? authorisedAmount.plus(
                        authorisedAmount.times(TIP_TOLERANCE, java.math.RoundingMode.CEILING))
                : authorisedAmount;

        if (amount.isGreaterThan(ceiling)) {
            // Without this a merchant can charge whatever it likes against an authorisation for a
            // coffee.
            throw new IllegalStateException("a clearing of " + amount + " exceeds the "
                    + (tipAllowed ? "authorisation plus tip tolerance of " : "authorisation of ")
                    + ceiling);
        }

        this.clearedAmount = amount;
        this.clearedAt = at;
        this.state = State.CLEARED;
        history.add(at + " cleared " + amount
                + (amount.equals(authorisedAmount) ? "" : " (authorised " + authorisedAmount + ")"));
    }

    /**
     * Raises an existing authorisation rather than taking out a second one.
     *
     * <p>The hotel case. A guest extends a stay, and the property needs more of their money
     * reserved. Placing a second authorisation reduces the guest's available balance <b>twice</b>
     * -- by the original and by the new total -- and the first only releases when it expires, up to
     * a week later. The guest is short of money they never spent, and the hotel's own system shows
     * nothing wrong.
     *
     * <p>An incremental authorisation replaces the amount on the existing one instead, so exactly
     * one reservation stands at any moment.
     *
     * @param newTotal the new total to reserve, not the increment
     */
    public void increment(Instant at, Money newTotal) {
        requireState(State.AUTHORISED);
        if (isExpiredAt(at)) {
            throw new IllegalStateException("the authorisation has expired and cannot be raised");
        }
        if (!newTotal.isGreaterThan(authorisedAmount)) {
            // Lowering it is not an increment: it is a partial reversal, which releases the
            // difference and is a different message with different accounting.
            throw new IllegalArgumentException("an increment raises the total; " + newTotal
                    + " is not above the standing " + authorisedAmount
                    + ". Lowering an authorisation is a partial reversal, not an increment");
        }
        Money increment = newTotal.minus(authorisedAmount);
        this.authorisedAmount = newTotal;
        history.add(at + " incremented by " + increment + " to " + newTotal);
    }

    /** How much has been added to the original reservation. */
    public Money incrementedBy() {
        return authorisedAmount.minus(originalAuthorisedAmount);
    }

    public boolean wasIncremented() {
        return authorisedAmount.isGreaterThan(originalAuthorisedAmount);
    }

    /** The difference between what was reserved and what was taken. */
    public Money clearingDifference() {
        if (clearedAmount == null) {
            return Money.zero(authorisedAmount.currency());
        }
        return clearedAmount.minus(authorisedAmount);
    }

    /** Whether the merchant took less than it reserved -- the fuel pump case. */
    public boolean isPartialCapture() {
        return clearedAmount != null && clearedAmount.isLessThan(authorisedAmount);
    }

    // ------------------------------------------------------------------ settlement

    /**
     * Money moves between the banks, net of interchange.
     *
     * <p>The issuer keeps the interchange, so the acquirer receives less than the cardholder was
     * charged. That difference is the issuer's revenue on the transaction and it is why card
     * issuing is a business rather than a service -- and it is entirely invisible to the
     * cardholder, whose ledger shows the full amount.
     */
    public void settle(Instant at, Money interchangeFee) {
        requireState(State.CLEARED);
        if (interchangeFee.isGreaterThan(clearedAmount)) {
            throw new IllegalArgumentException("interchange cannot exceed the transaction");
        }
        this.interchange = interchangeFee;
        this.settledNet = clearedAmount.minus(interchangeFee);
        this.settledAt = at;
        this.state = State.SETTLED;
        history.add(at + " settled " + settledNet + " net of " + interchangeFee + " interchange");
    }

    /** What the cardholder is charged: the cleared amount, in full. */
    public Optional<Money> cardholderCharge() {
        return Optional.ofNullable(clearedAmount);
    }

    /** What the acquirer receives: less, by the interchange. */
    public Optional<Money> acquirerReceives() {
        return Optional.ofNullable(settledNet);
    }

    /** What the issuer earns. */
    public Optional<Money> interchangeEarned() {
        return Optional.ofNullable(interchange);
    }

    // ------------------------------------------------------------------ reading

    private void requireState(State expected) {
        if (state != expected) {
            throw new IllegalStateException(
                    "expected " + expected + " and this transaction is " + state);
        }
    }

    public String authorisationCode() {
        return authorisationCode;
    }

    public Money authorisedAmount() {
        return authorisedAmount;
    }

    public State state() {
        return state;
    }

    public Optional<Money> clearedAmount() {
        return Optional.ofNullable(clearedAmount);
    }

    public Optional<Instant> clearedAt() {
        return Optional.ofNullable(clearedAt);
    }

    public Optional<Instant> settledAt() {
        return Optional.ofNullable(settledAt);
    }

    /** Whether the ledger should show this transaction at all. Only after clearing. */
    public boolean affectsLedgerBalance() {
        return state == State.CLEARED || state == State.SETTLED;
    }

    public List<String> history() {
        return List.copyOf(history);
    }

    @Override
    public String toString() {
        return "CardTransaction[" + authorisationCode + " " + authorisedAmount + " " + state
                + (clearedAmount == null ? "" : ", cleared " + clearedAmount) + "]";
    }
}
