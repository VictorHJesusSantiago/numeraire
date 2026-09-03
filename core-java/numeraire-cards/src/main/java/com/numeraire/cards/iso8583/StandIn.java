package com.numeraire.cards.iso8583;

import com.numeraire.common.money.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Stand-in processing: what the network does when the issuer does not answer.
 *
 * <p>An issuer's authorisation system goes down. The cardholder is at a till. Somebody has to
 * decide, and the network decides — under rules the issuer set in advance, and <b>at the issuer's
 * risk</b>. Every stand-in approval is a transaction the issuer never saw and is liable for
 * regardless.
 *
 * <p>That asymmetry is the whole design problem. Declining everything protects the issuer from loss
 * and hands its cardholders a card that stops working whenever a server restarts, which is a
 * commercial disaster of a different kind. So the parameters are a deliberate purchase of risk:
 *
 * <ul>
 *   <li><b>A ceiling per transaction.</b> Small purchases go through; a large one waits.
 *   <li><b>A cumulative ceiling per card</b> while the issuer is away, because a fraudster who
 *       discovers stand-in is running will not make one purchase.
 *   <li><b>A hard stop on anything already known bad</b> — a card reported lost is declined in
 *       stand-in as certainly as it would be online, because that list is held by the network too.
 * </ul>
 *
 * <p>The timeout that triggers stand-in is short and it matters: a terminal waits a few seconds and
 * a cardholder waits far less. Setting it generously means stand-in never engages and the
 * transaction simply fails.
 */
public final class StandIn {

    /** How long the network waits for the issuer before deciding itself. */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(7);

    private final Money perTransactionCeiling;
    private final Money cumulativeCeiling;
    private final Duration timeout;
    private final List<String> blockedCards = new ArrayList<>();
    private final java.util.Map<String, Long> spentByCard = new java.util.HashMap<>();

    public StandIn(Money perTransactionCeiling, Money cumulativeCeiling, Duration timeout) {
        this.perTransactionCeiling = Objects.requireNonNull(perTransactionCeiling, "perTransaction");
        this.cumulativeCeiling = Objects.requireNonNull(cumulativeCeiling, "cumulative");
        this.timeout = Objects.requireNonNull(timeout, "timeout");
        if (cumulativeCeiling.isLessThan(perTransactionCeiling)) {
            throw new IllegalArgumentException(
                    "a cumulative ceiling below the per-transaction one makes the second unusable");
        }
    }

    /** The issuer's stand-in parameters, with the network's default timeout. */
    public static StandIn withCeilings(Money perTransaction, Money cumulative) {
        return new StandIn(perTransaction, cumulative, DEFAULT_TIMEOUT);
    }

    /** A card the network knows is bad. Declined in stand-in as certainly as online. */
    public StandIn block(String pan) {
        blockedCards.add(pan);
        return this;
    }

    /** Whether the issuer's silence has lasted long enough to stand in. */
    public boolean shouldStandIn(Instant sentAt, Instant now) {
        return Duration.between(sentAt, now).compareTo(timeout) >= 0;
    }

    /** What the network decides, and why. */
    public record Decision(boolean approved, String responseCode, String reason) {

        public boolean isDeclined() {
            return !approved;
        }
    }

    /**
     * Decides on the issuer's behalf.
     *
     * <p>Every approval here is a transaction the issuer never saw and carries the loss on. The
     * ceilings are what bound that, and they are the issuer's own purchase of risk against the
     * commercial cost of a card that stops working whenever a server restarts.
     */
    public Decision decide(String pan, Money amount) {
        if (blockedCards.contains(pan)) {
            // That list is held by the network too, so stand-in is no weaker here than online.
            return new Decision(false, "41", "the card is blocked");
        }
        if (amount.isGreaterThan(perTransactionCeiling)) {
            return new Decision(false, "61",
                    "above the stand-in ceiling of " + perTransactionCeiling);
        }

        long spent = spentByCard.getOrDefault(pan, 0L);
        Money cumulative = Money.ofMinor(spent, amount.currency()).plus(amount);
        if (cumulative.isGreaterThan(cumulativeCeiling)) {
            // A fraudster who discovers stand-in is running will not make one purchase.
            return new Decision(false, "65",
                    "above the cumulative stand-in ceiling of " + cumulativeCeiling);
        }

        spentByCard.put(pan, cumulative.minorUnits());
        return new Decision(true, "00", "approved in stand-in, at the issuer's risk");
    }

    /** What has been approved on a card while the issuer has been away. */
    public Money spentOn(String pan, com.numeraire.common.money.CurrencyUnit currency) {
        return Money.ofMinor(spentByCard.getOrDefault(pan, 0L), currency);
    }

    /**
     * Builds the response the terminal receives.
     *
     * <p>Field 39 carries the code and field 38 an authorisation identifier the issuer will see
     * later, when it comes back and is told what was approved without it.
     */
    public Iso8583Message respondTo(Iso8583Message request, Decision decision) {
        Iso8583Message response = new Iso8583Message(request.responseMti())
                .set(39, decision.responseCode());

        for (int field : new int[] {2, 3, 4, 11, 41, 49}) {
            request.get(field).ifPresent(value -> response.set(field, value));
        }
        if (decision.approved()) {
            response.set(38, "STANDIN");
        }
        return response;
    }

    /** The timeout in force. */
    public Duration timeout() {
        return timeout;
    }

    public Money perTransactionCeiling() {
        return perTransactionCeiling;
    }

    public Money cumulativeCeiling() {
        return cumulativeCeiling;
    }

    @Override
    public String toString() {
        return "StandIn[" + perTransactionCeiling + " per transaction, " + cumulativeCeiling
                + " cumulative, after " + timeout.toSeconds() + "s]";
    }
}
