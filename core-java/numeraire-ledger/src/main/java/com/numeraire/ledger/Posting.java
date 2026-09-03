package com.numeraire.ledger;

import com.numeraire.common.money.Money;
import java.util.Objects;

/**
 * One line of a journal entry: an amount, on one side, against one account.
 *
 * <p>The amount is always positive. A negative debit is a credit, and allowing both representations
 * means the same movement can be written two ways -- which breaks every comparison, every
 * aggregation by side, and any attempt to check that an entry balances. The side carries the
 * direction; the amount carries the magnitude; neither carries both.
 *
 * <p>Zero is refused for the same reason a blank line is refused in a payment file: it is never
 * intentional. It is a rounding step that produced nothing, or a loop that ran once too often, and
 * it clutters an audit trail that someone eventually has to read line by line.
 */
public record Posting(AccountCode account, Side side, Money amount, String narrative) {

    public Posting {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(amount, "amount");
        if (!amount.isPositive()) {
            throw new IllegalArgumentException(
                    "a posting amount is positive and the side carries the direction; got " + amount);
        }
    }

    public static Posting debit(AccountCode account, Money amount) {
        return new Posting(account, Side.DEBIT, amount, null);
    }

    public static Posting credit(AccountCode account, Money amount) {
        return new Posting(account, Side.CREDIT, amount, null);
    }

    public static Posting debit(AccountCode account, Money amount, String narrative) {
        return new Posting(account, Side.DEBIT, amount, narrative);
    }

    public static Posting credit(AccountCode account, Money amount, String narrative) {
        return new Posting(account, Side.CREDIT, amount, narrative);
    }

    public boolean isDebit() {
        return side.isDebit();
    }

    public boolean isCredit() {
        return side.isCredit();
    }

    /**
     * The same amount on the other side.
     *
     * <p>This is how a reversal is built. Reversing by deleting the original is the alternative and
     * it is not available: the ledger is append-only, because an entry that can vanish cannot be
     * audited and a balance that was reported last month has to stay explicable.
     */
    public Posting reversed() {
        return new Posting(account, side.opposite(), amount,
                narrative == null ? "reversal" : "reversal of: " + narrative);
    }

    /**
     * The effect on the account's balance, signed against that account's own normal side.
     *
     * <p>A debit to an asset is an increase and a debit to a liability is a decrease, so this needs
     * the account type. It is the only place in the ledger where a signed number appears, and it is
     * deliberately a derived value rather than something stored.
     */
    public Money signedEffectOn(AccountType type) {
        return side == type.increasesOn() ? amount : amount.negated();
    }

    @Override
    public String toString() {
        return side.code() + " " + account + " " + amount
                + (narrative == null ? "" : " -- " + narrative);
    }
}
