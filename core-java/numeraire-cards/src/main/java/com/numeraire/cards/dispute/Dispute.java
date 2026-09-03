package com.numeraire.cards.dispute;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The dispute cycle: chargeback, representment, pre-arbitration, arbitration.
 *
 * <p>Each stage has a deadline, and <b>a missed deadline is a loss with no appeal</b>. That is the
 * single most important operational fact about disputes: most money lost to chargebacks is not lost
 * on the merits, it is lost because nobody answered in time. The deadlines are short -- thirty days
 * at the representment stage -- and they run from the network's notification rather than from when
 * anyone happened to read it.
 *
 * <p>The economics of arbitration are deliberately punitive on both sides. Escalating costs a fee
 * of a few hundred dollars plus the network's ruling fee, and the loser pays both. On a fifty-
 * dollar transaction, arbitration is irrational for either party however clearly right they are --
 * which is the design: the networks want the parties to settle, and the fee structure makes small
 * disputes not worth fighting. A merchant that "wins on principle" at arbitration on a small ticket
 * has lost money doing it.
 *
 * <p>Partial representment is allowed and under-used: a merchant that shipped three of four items
 * can represent for the three it did ship, rather than losing all four.
 */
public final class Dispute {

    /** The merchant's window to answer a chargeback. */
    public static final int REPRESENTMENT_DAYS = 30;

    /** The issuer's window to escalate after a representment. */
    public static final int PRE_ARBITRATION_DAYS = 30;

    /** The window to take it to the network. */
    public static final int ARBITRATION_DAYS = 10;

    private final String transactionReference;
    private final Money transactionAmount;
    private final LocalDate transactionDate;
    private final ChargebackReason reason;
    private final Authentication authentication;
    private final boolean cardPresent;

    private Stage stage = Stage.NONE;
    private LocalDate stageEnteredOn;
    private Money disputedAmount;
    private Outcome outcome;
    private final List<String> history = new ArrayList<>();

    public enum Stage {
        /** Nothing has happened. */
        NONE,
        /** The issuer took the money back. */
        CHARGEBACK,
        /** The merchant answered. */
        REPRESENTMENT,
        /** The issuer rejected the answer. */
        PRE_ARBITRATION,
        /** The network is deciding. */
        ARBITRATION,
        /** It is over. */
        CLOSED
    }

    public enum Outcome {
        /** The merchant keeps the money. */
        MERCHANT_WINS,
        /** The cardholder keeps the money. */
        ISSUER_WINS,
        /** The merchant chose not to fight. */
        ACCEPTED,
        /** Nobody answered in time. */
        TIMED_OUT
    }

    public Dispute(
            String transactionReference,
            Money transactionAmount,
            LocalDate transactionDate,
            ChargebackReason reason,
            Authentication authentication,
            boolean cardPresent) {
        this.transactionReference = Objects.requireNonNull(transactionReference, "reference");
        this.transactionAmount = Objects.requireNonNull(transactionAmount, "amount");
        this.transactionDate = Objects.requireNonNull(transactionDate, "date");
        this.reason = Objects.requireNonNull(reason, "reason");
        this.authentication = Objects.requireNonNull(authentication, "authentication");
        this.cardPresent = cardPresent;
    }

    // ------------------------------------------------------------------ liability

    /**
     * Whether the merchant carries the fraud risk on this transaction.
     *
     * <p>Only for fraud reasons, and only when authentication did not shift it. A merchant that
     * authenticated and then failed to deliver is still liable for the non-delivery: 3-D Secure
     * moves fraud liability and nothing else.
     */
    public boolean merchantCarriesFraudLiability() {
        if (!reason.shiftsWithAuthentication()) {
            return true;
        }
        if (cardPresent) {
            // At a terminal, the EMV shift decides it rather than 3-D Secure. A chip-capable
            // terminal that read the chip moves counterfeit liability to the issuer.
            return reason != ChargebackReason.FRAUD_COUNTERFEIT;
        }
        return !authentication.shiftsLiability();
    }

    /**
     * Whether this chargeback should have reached the merchant at all.
     *
     * <p>A fraud chargeback on an authenticated card-not-present transaction is the issuer's own
     * loss, and a merchant receiving one should challenge it on that basis rather than on the
     * evidence.
     */
    public boolean isWronglyAssigned() {
        return reason.shiftsWithAuthentication()
                && !cardPresent
                && authentication.shiftsLiability();
    }

    // ------------------------------------------------------------------ the cycle

    public void chargeback(LocalDate on, Money amount) {
        if (stage != Stage.NONE) {
            throw new IllegalStateException("this dispute is already at " + stage);
        }
        long age = ChronoUnit.DAYS.between(transactionDate, on);
        if (age > reason.deadlineDays()) {
            throw new IllegalStateException("a " + reason.code() + " chargeback must be raised "
                    + "within " + reason.deadlineDays() + " days and this is day " + age);
        }
        if (amount.isGreaterThan(transactionAmount)) {
            throw new IllegalArgumentException("a chargeback of " + amount
                    + " exceeds the transaction of " + transactionAmount);
        }
        this.stage = Stage.CHARGEBACK;
        this.stageEnteredOn = on;
        this.disputedAmount = amount;
        history.add(on + " chargeback " + amount + " under " + reason.code());
    }

    /** The merchant accepts it. Cheapest when the evidence is weak, and often the right answer. */
    public void accept(LocalDate on) {
        requireStage(Stage.CHARGEBACK);
        close(Outcome.ACCEPTED, on, "accepted by the merchant");
    }

    /**
     * The merchant answers, in full or in part.
     *
     * @param amount how much is being contested -- less than the whole where only part is defensible
     */
    public void represent(LocalDate on, Money amount, String evidence) {
        requireStage(Stage.CHARGEBACK);
        if (isOverdue(on)) {
            throw new IllegalStateException("the representment window closed on "
                    + deadline().orElseThrow() + " and this is " + on
                    + "; a missed deadline is a loss with no appeal");
        }
        if (amount.isGreaterThan(disputedAmount)) {
            throw new IllegalArgumentException("cannot represent for more than was charged back");
        }
        this.stage = Stage.REPRESENTMENT;
        this.stageEnteredOn = on;
        this.disputedAmount = amount;
        history.add(on + " represented " + amount + ": " + evidence);
    }

    /** The issuer rejects the representment. */
    public void preArbitration(LocalDate on, String reasonGiven) {
        requireStage(Stage.REPRESENTMENT);
        if (isOverdue(on)) {
            throw new IllegalStateException("the pre-arbitration window closed on "
                    + deadline().orElseThrow());
        }
        this.stage = Stage.PRE_ARBITRATION;
        this.stageEnteredOn = on;
        history.add(on + " pre-arbitration: " + reasonGiven);
    }

    /** Either party takes it to the network. */
    public void arbitrate(LocalDate on) {
        requireStage(Stage.PRE_ARBITRATION);
        this.stage = Stage.ARBITRATION;
        this.stageEnteredOn = on;
        history.add(on + " escalated to arbitration");
    }

    public void rule(LocalDate on, Outcome outcome) {
        if (stage != Stage.ARBITRATION && stage != Stage.REPRESENTMENT) {
            throw new IllegalStateException("nothing to rule on at " + stage);
        }
        close(outcome, on, "ruled " + outcome);
    }

    /** Nobody answered. The party whose turn it was loses. */
    public void timeOut(LocalDate on) {
        if (!isOverdue(on)) {
            throw new IllegalStateException("the window has not closed yet");
        }
        close(Outcome.TIMED_OUT, on, "no response within the window");
    }

    private void close(Outcome outcome, LocalDate on, String note) {
        this.outcome = outcome;
        this.stage = Stage.CLOSED;
        history.add(on + " closed: " + note);
    }

    private void requireStage(Stage expected) {
        if (stage != expected) {
            throw new IllegalStateException("expected " + expected + " and this dispute is at "
                    + stage);
        }
    }

    // ------------------------------------------------------------------ deadlines

    /** When the current stage must be answered by. */
    public Optional<LocalDate> deadline() {
        if (stageEnteredOn == null) {
            return Optional.empty();
        }
        return switch (stage) {
            case CHARGEBACK -> Optional.of(stageEnteredOn.plusDays(REPRESENTMENT_DAYS));
            case REPRESENTMENT -> Optional.of(stageEnteredOn.plusDays(PRE_ARBITRATION_DAYS));
            case PRE_ARBITRATION -> Optional.of(stageEnteredOn.plusDays(ARBITRATION_DAYS));
            default -> Optional.empty();
        };
    }

    public boolean isOverdue(LocalDate on) {
        return deadline().map(on::isAfter).orElse(false);
    }

    public long daysRemaining(LocalDate on) {
        return deadline().map(by -> ChronoUnit.DAYS.between(on, by)).orElse(0L);
    }

    // ------------------------------------------------------------------ economics

    /**
     * Whether escalating is worth the money, given the fees.
     *
     * <p>The fee structure is deliberately punitive: the loser pays the filing fee and the ruling
     * fee both. On a small ticket, arbitration is irrational for either party however clearly right
     * they are -- which is the design, because the networks want the parties to settle.
     */
    public boolean arbitrationIsWorthIt(Money filingFee, Money rulingFee) {
        return disputedAmount != null
                && disputedAmount.isGreaterThan(filingFee.plus(rulingFee));
    }

    public String transactionReference() {
        return transactionReference;
    }

    public Money transactionAmount() {
        return transactionAmount;
    }

    public Optional<Money> disputedAmount() {
        return Optional.ofNullable(disputedAmount);
    }

    public ChargebackReason reason() {
        return reason;
    }

    public Authentication authentication() {
        return authentication;
    }

    public Stage stage() {
        return stage;
    }

    public Optional<Outcome> outcome() {
        return Optional.ofNullable(outcome);
    }

    public List<String> history() {
        return List.copyOf(history);
    }

    @Override
    public String toString() {
        return "Dispute[" + transactionReference + " " + reason.code() + " " + stage
                + (outcome == null ? "" : " -> " + outcome) + "]";
    }
}
