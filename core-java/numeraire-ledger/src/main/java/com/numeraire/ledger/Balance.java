package com.numeraire.ledger;

import com.numeraire.common.money.Money;
import java.util.Objects;

/**
 * What an account holds: the debits, the credits, and the net seen from the account's own side.
 *
 * <p>Both totals are kept rather than just the difference. An account with a thousand reais of
 * debits and a thousand of credits is not the same as one that has never been used, and a report
 * that shows only the net cannot tell them apart -- which matters for dormancy, for turnover
 * reporting, and for spotting an account being used to pass money through.
 */
public record Balance(LedgerAccount account, Money debits, Money credits) {

    public Balance {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(debits, "debits");
        Objects.requireNonNull(credits, "credits");
    }

    /**
     * The balance from the account's own perspective: positive when it holds what it should.
     *
     * <p>A customer deposit is a liability, so credits increase it and a customer with money has a
     * positive balance here. Presenting the raw debit-minus-credit figure instead shows every
     * depositor as negative, which is correct bookkeeping and unusable on a statement.
     */
    public Money signed() {
        return account.type().increasesOn() == Side.DEBIT
                ? debits.minus(credits)
                : credits.minus(debits);
    }

    /** Debits minus credits, the raw form used by a trial balance. */
    public Money net() {
        return debits.minus(credits);
    }

    /** The side the balance sits on, or empty when it is zero. */
    public java.util.Optional<Side> side() {
        Money net = net();
        if (net.isZero()) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(net.isPositive() ? Side.DEBIT : Side.CREDIT);
    }

    public boolean isZero() {
        return net().isZero();
    }

    /** Whether the account sits on the side it is supposed to. */
    public boolean isOnItsNormalSide() {
        return signed().isPositiveOrZero();
    }

    /** Total movement through the account, both sides. Turnover, not balance. */
    public Money turnover() {
        return debits.plus(credits);
    }

    public boolean hasMovement() {
        return !turnover().isZero();
    }

    @Override
    public String toString() {
        return account.code() + " " + signed() + " (D " + debits + " / C " + credits + ")";
    }
}
