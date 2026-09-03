package com.numeraire.accounts;

import com.numeraire.common.money.Money;
import java.util.Objects;
import java.util.Optional;

/**
 * The answer to "may this account be debited": yes with the balance that would remain, or no with
 * a reason.
 *
 * <p>Carrying the reason rather than returning a boolean is what lets the caller tell a cardholder
 * something true. It also carries the available balance on a refusal, which the fraud and limit
 * engines use -- a decline for one real short of the amount is a very different signal from one for
 * an account that is empty.
 */
public record DebitDecision(boolean approved, DeclineReason reason, Money availableBalance) {

    public DebitDecision {
        Objects.requireNonNull(availableBalance, "availableBalance");
        if (approved && reason != null) {
            throw new IllegalArgumentException("an approved decision has no decline reason");
        }
        if (!approved && reason == null) {
            throw new IllegalArgumentException("a refusal must say why");
        }
    }

    public static DebitDecision approved(Money remaining) {
        return new DebitDecision(true, null, remaining);
    }

    public static DebitDecision refused(DeclineReason reason, Money available) {
        return new DebitDecision(false, reason, available);
    }

    public boolean isRefused() {
        return !approved;
    }

    public Optional<DeclineReason> declineReason() {
        return Optional.ofNullable(reason);
    }

    /** The ISO 8583 field 39 value: 00 when approved. */
    public String responseCode() {
        return approved ? "00" : reason.iso8583ResponseCode();
    }

    /** @throws InsufficientFundsException if this decision was a refusal. */
    public void require() {
        if (!approved) {
            throw new InsufficientFundsException(reason, availableBalance);
        }
    }

    @Override
    public String toString() {
        return approved
                ? "approved, " + availableBalance + " would remain"
                : "refused: " + reason + " (" + availableBalance + " available)";
    }
}
