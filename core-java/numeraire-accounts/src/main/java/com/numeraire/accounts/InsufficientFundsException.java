package com.numeraire.accounts;

import com.numeraire.common.money.Money;

/**
 * Thrown when a debit is attempted that the account cannot support.
 *
 * <p>It carries the reason and the available balance, because the caller almost always needs both:
 * the payment rail needs a response code, and the customer channel needs to say how much is
 * actually there.
 */
public class InsufficientFundsException extends AccountException {

    private static final long serialVersionUID = 1L;

    private final DeclineReason reason;
    private final Money available;

    public InsufficientFundsException(DeclineReason reason, Money available) {
        super(reason.customerMessage() + " (" + available + " disponivel)");
        this.reason = reason;
        this.available = available;
    }

    public DeclineReason reason() {
        return reason;
    }

    public Money availableBalance() {
        return available;
    }
}
