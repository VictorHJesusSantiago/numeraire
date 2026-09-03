package com.numeraire.pix.withdrawal;

import com.numeraire.common.money.Money;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Pix Saque and Pix Troco: taking cash out at a shop instead of a cash machine.
 *
 * <p>The two are the same mechanism with a different trigger. <b>Saque</b> is a withdrawal on its
 * own: the customer wants cash and the shop hands it over. <b>Troco</b> is cash alongside a
 * purchase: the customer buys something and takes cash as well, in one operation.
 *
 * <p>The economics are the point. A shop holding cash it would otherwise pay to have collected is
 * happy to give it away, and the customer's bank pays a fee for the service -- so a network of cash
 * points appears in places no bank would put a machine, at no capital cost to anyone. That is why
 * the product exists.
 *
 * <p>The limits exist because the risk is coercion. Someone forced to withdraw at a shop at
 * midnight is the scenario, and the night limit is set low enough that the loss is bounded:
 *
 * <ul>
 *   <li><b>R$ 500 by day</b>, between 06:00 and 20:00.
 *   <li><b>R$ 100 by night</b>, outside it.
 * </ul>
 *
 * <p>The night window is the customer's local time, and applying the day limit at 21:00 because the
 * server is in another timezone hands an attacker five times the amount.
 */
public record PixWithdrawal(
        Kind kind, Money withdrawalAmount, Money purchaseAmount, LocalTime localTime,
        String agentIspb, boolean agentRegistered) {

    /** The daytime ceiling. */
    public static final String DAY_LIMIT = "500.00";

    /** The night-time ceiling, set low because the risk is coercion. */
    public static final String NIGHT_LIMIT = "100.00";

    public static final LocalTime DAY_STARTS = LocalTime.of(6, 0);
    public static final LocalTime DAY_ENDS = LocalTime.of(20, 0);

    public enum Kind {
        /** Cash on its own. */
        SAQUE,
        /** Cash alongside a purchase. */
        TROCO
    }

    public PixWithdrawal {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(withdrawalAmount, "withdrawalAmount");
        Objects.requireNonNull(localTime, "localTime");
        Objects.requireNonNull(agentIspb, "agentIspb");

        if (!withdrawalAmount.isPositive()) {
            throw new IllegalArgumentException("a withdrawal is a positive amount");
        }
        if (kind == Kind.TROCO && (purchaseAmount == null || !purchaseAmount.isPositive())) {
            // Troco without a purchase is a Saque, and calling it Troco misreports the operation to
            // the scheme and to the agent's own accounting.
            throw new IllegalArgumentException(
                    "Pix Troco accompanies a purchase; cash on its own is Pix Saque");
        }
        if (kind == Kind.SAQUE && purchaseAmount != null && purchaseAmount.isPositive()) {
            throw new IllegalArgumentException(
                    "Pix Saque is cash on its own; cash with a purchase is Pix Troco");
        }
    }

    public static PixWithdrawal saque(
            Money amount, LocalTime at, String agentIspb, boolean registered) {
        return new PixWithdrawal(Kind.SAQUE, amount, null, at, agentIspb, registered);
    }

    public static PixWithdrawal troco(
            Money cash, Money purchase, LocalTime at, String agentIspb, boolean registered) {
        return new PixWithdrawal(Kind.TROCO, cash, purchase, at, agentIspb, registered);
    }

    /**
     * Whether this is inside the daytime window.
     *
     * <p>The customer's local time. Applying the day limit at 21:00 because the server is in
     * another timezone hands an attacker five times the amount.
     */
    public boolean isDaytime() {
        return !localTime.isBefore(DAY_STARTS) && localTime.isBefore(DAY_ENDS);
    }

    /** The ceiling that applies right now. */
    public Money limit() {
        return Money.of(isDaytime() ? DAY_LIMIT : NIGHT_LIMIT,
                withdrawalAmount.currency());
    }

    /** What the customer's account is debited: the cash, plus the purchase on a Troco. */
    public Money totalDebited() {
        return kind == Kind.TROCO
                ? withdrawalAmount.plus(purchaseAmount)
                : withdrawalAmount;
    }

    /** Whether the operation may proceed, and why not when it may not. */
    public Decision authorise() {
        if (!agentRegistered) {
            // An unregistered agent is not in the scheme and there is nobody to settle with.
            return new Decision(false, "AGENT_NOT_REGISTERED",
                    "the agent " + agentIspb + " is not registered to provide cash");
        }
        if (withdrawalAmount.isGreaterThan(limit())) {
            return new Decision(false, "ABOVE_LIMIT",
                    "the " + (isDaytime() ? "daytime" : "night-time") + " limit is " + limit());
        }
        return new Decision(true, null, null);
    }

    /** Whether the operation may proceed. */
    public record Decision(boolean allowed, String code, String reason) {

        public boolean isRefused() {
            return !allowed;
        }
    }

    /**
     * The fee the customer's bank pays the agent.
     *
     * <p>This is the mechanism that makes the network exist: the shop is paid for cash it would
     * otherwise have collected, so cash points appear where no bank would put a machine.
     */
    public Money agentFee(Money perOperationFee) {
        return perOperationFee;
    }

    @Override
    public String toString() {
        return kind + " " + withdrawalAmount + " at " + localTime
                + (isDaytime() ? " (day)" : " (night)") + ", limit " + limit();
    }
}
