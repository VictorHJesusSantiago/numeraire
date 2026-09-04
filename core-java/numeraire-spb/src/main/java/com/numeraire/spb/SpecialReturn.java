package com.numeraire.spb;

import com.numeraire.common.money.Money;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The MED -- Mecanismo Especial de Devolução -- the Pix return mechanism for fraud.
 *
 * <p>Pix is irrevocable by design. That is what makes it settle in seconds, and it is also what
 * made it the preferred instrument of every scam in Brazil: money sent under coercion or deception
 * was simply gone. The MED is the answer, and it is deliberately narrow -- a general right to
 * reverse would destroy the finality the whole system is built on.
 *
 * <p>The rules that define that narrowness:
 *
 * <ul>
 *   <li><b>Eighty days</b> from the transaction to open a claim, and no longer.
 *   <li><b>Only two grounds</b>: a founded suspicion of fraud, or an operational failure at one of
 *       the institutions. "I changed my mind" and "the goods never arrived" are not grounds -- a
 *       commercial dispute is not a MED, and treating it as one is the misuse the mechanism is
 *       policed against.
 *   <li><b>The funds are blocked immediately</b> if they are still there, before anyone has decided
 *       anything. Speed is the point: a scam moves money through three accounts in twenty minutes,
 *       and a mechanism that deliberates first recovers nothing.
 *   <li><b>Seven days</b> for the receiving institution to analyse and decide.
 * </ul>
 *
 * <p><b>Partial recovery is the normal outcome.</b> The money has usually been partly spent by the
 * time the claim is opened, and the mechanism returns what is left rather than making the receiving
 * institution good for the difference. A model that assumes all-or-nothing is wrong about most real
 * cases.
 */
public final class SpecialReturn {

    /** The window to open a claim, in days from the transaction. */
    public static final int CLAIM_WINDOW_DAYS = 80;

    /** The receiving institution's window to decide. */
    public static final int ANALYSIS_DAYS = 7;

    private final String endToEndId;
    private final Money originalAmount;
    private final Instant transactionAt;
    private final Ground ground;

    private Status status = Status.NOT_OPENED;
    private Instant openedAt;
    private Money blocked;
    private Money returned;
    private Instant decidedAt;
    private String decision;
    private final List<String> history = new ArrayList<>();

    /** The only two things a MED may be opened for. */
    public enum Ground {
        /**
         * A founded suspicion of fraud: a scam, coercion, a stolen device.
         *
         * <p>Not a commercial dispute. Goods that never arrived are a matter between the buyer and
         * the seller, and opening a MED for one is the misuse the mechanism is policed against.
         */
        FRAUD("fundada suspeita de fraude"),

        /** An operational failure at one of the institutions: a duplicate, a wrong routing. */
        OPERATIONAL_FAILURE("falha operacional no sistema");

        private final String description;

        Ground(String description) {
            this.description = description;
        }

        public String description() {
            return description;
        }
    }

    public enum Status {
        NOT_OPENED,
        /** Opened, funds blocked where they were found. */
        OPEN,
        /** Analysed and accepted: money going back. */
        ACCEPTED,
        /** Analysed and refused. */
        REFUSED,
        /** The window closed with no decision. */
        EXPIRED
    }

    public SpecialReturn(
            String endToEndId, Money originalAmount, Instant transactionAt, Ground ground) {
        this.endToEndId = Objects.requireNonNull(endToEndId, "endToEndId");
        this.originalAmount = Objects.requireNonNull(originalAmount, "originalAmount");
        this.transactionAt = Objects.requireNonNull(transactionAt, "transactionAt");
        this.ground = Objects.requireNonNull(ground, "ground");
        if (!originalAmount.isPositive()) {
            throw new IllegalArgumentException("a return concerns a positive amount");
        }
    }

    /**
     * Opens the claim and blocks whatever is still in the receiving account.
     *
     * <p>Blocking happens before anyone has decided anything, which is the design: a scam moves
     * money through three accounts in twenty minutes, and a mechanism that deliberates first
     * recovers nothing.
     *
     * @param availableInReceivingAccount how much is still there
     */
    public void open(Instant at, Money availableInReceivingAccount) {
        if (status != Status.NOT_OPENED) {
            throw new IllegalStateException("this claim is already " + status);
        }
        long days = ChronoUnit.DAYS.between(transactionAt, at);
        if (days > CLAIM_WINDOW_DAYS) {
            throw new IllegalStateException("a MED must be opened within " + CLAIM_WINDOW_DAYS
                    + " days of the transaction and this is day " + days);
        }
        if (days < 0) {
            throw new IllegalStateException("a claim cannot precede the transaction");
        }

        this.status = Status.OPEN;
        this.openedAt = at;
        // Only what is there. The mechanism returns what is left rather than making the receiving
        // institution good for the difference.
        this.blocked = availableInReceivingAccount.min(originalAmount);
        history.add(at + " opened on " + ground + ", blocked " + blocked);
    }

    /** The receiving institution accepts: the blocked funds go back. */
    public void accept(Instant at, String reasonGiven) {
        requireOpen(at);
        this.status = Status.ACCEPTED;
        this.returned = blocked;
        this.decidedAt = at;
        this.decision = reasonGiven;
        history.add(at + " accepted, returning " + returned + ": " + reasonGiven);
    }

    /** The receiving institution refuses: nothing goes back and the block is lifted. */
    public void refuse(Instant at, String reasonGiven) {
        requireOpen(at);
        this.status = Status.REFUSED;
        this.returned = Money.zero(originalAmount.currency());
        this.decidedAt = at;
        this.decision = reasonGiven;
        history.add(at + " refused: " + reasonGiven);
    }

    private void requireOpen(Instant at) {
        if (status != Status.OPEN) {
            throw new IllegalStateException("this claim is " + status + " and cannot be decided");
        }
        if (isAnalysisOverdue(at)) {
            throw new IllegalStateException("the analysis window closed on "
                    + analysisDeadline().orElseThrow());
        }
    }

    /** The analysis window closed with no decision. */
    public void expire(Instant at) {
        if (status != Status.OPEN) {
            throw new IllegalStateException("this claim is " + status);
        }
        if (!isAnalysisOverdue(at)) {
            throw new IllegalStateException("the analysis window has not closed");
        }
        this.status = Status.EXPIRED;
        this.returned = Money.zero(originalAmount.currency());
        history.add(at + " expired with no decision");
    }

    // ------------------------------------------------------------------ reading

    /** The last moment a claim may be opened. */
    public Instant claimDeadline() {
        return transactionAt.plus(CLAIM_WINDOW_DAYS, ChronoUnit.DAYS);
    }

    public Optional<Instant> analysisDeadline() {
        return Optional.ofNullable(openedAt)
                .map(at -> at.plus(ANALYSIS_DAYS, ChronoUnit.DAYS));
    }

    public boolean isAnalysisOverdue(Instant at) {
        return analysisDeadline().map(at::isAfter).orElse(false);
    }

    /**
     * How much came back, against how much was sent.
     *
     * <p>Usually less. The money has often been partly spent by the time the claim is opened, and a
     * model assuming all-or-nothing is wrong about most real cases.
     */
    public Money returnedAmount() {
        return returned == null ? Money.zero(originalAmount.currency()) : returned;
    }

    /** What the victim does not get back. */
    public Money unrecovered() {
        return originalAmount.minus(returnedAmount());
    }

    public boolean isFullRecovery() {
        return returnedAmount().equals(originalAmount);
    }

    public boolean isPartialRecovery() {
        return returnedAmount().isPositive() && !isFullRecovery();
    }

    public String endToEndId() {
        return endToEndId;
    }

    public Money originalAmount() {
        return originalAmount;
    }

    public Ground ground() {
        return ground;
    }

    public Status status() {
        return status;
    }

    public Optional<Money> blockedAmount() {
        return Optional.ofNullable(blocked);
    }

    public Optional<String> decision() {
        return Optional.ofNullable(decision);
    }

    public List<String> history() {
        return List.copyOf(history);
    }

    @Override
    public String toString() {
        return "MED[" + endToEndId + " " + originalAmount + " " + ground + " " + status
                + (returned == null ? "" : ", returned " + returned) + "]";
    }
}
