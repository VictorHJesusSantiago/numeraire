package com.numeraire.fx;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;

/**
 * Herstatt risk: paying one leg of a foreign exchange trade and not receiving the other.
 *
 * <p>Named after Bankhaus Herstatt, which German regulators closed at 15:30 on 26 June 1974 --
 * after it had received Deutsche Marks in Frankfurt that morning and before its New York
 * correspondent made the corresponding dollar payments. The counterparties had paid and were not
 * paid. The loss was not a credit loss in the ordinary sense: nobody had defaulted on a loan, the
 * banks simply performed one side of a simultaneous exchange that turned out not to be
 * simultaneous.
 *
 * <p><b>The exposure is the full principal, not a market movement.</b> That is what makes it
 * different from every other fx risk: a bank losing on a rate move loses a percentage, and a bank
 * caught by settlement risk loses everything it paid. For a large trade the exposure for a few
 * hours exceeds the bank's entire capital.
 *
 * <p>The cause is time zones. A yen-dollar trade pays yen in Tokyo hours and dollars in New York
 * hours, and the gap between the two is unavoidable in a bilateral settlement -- so the window is a
 * function of which currencies, not of who the counterparty is. Payment-versus-payment settlement
 * closes it by making the two legs conditional on each other, which is what CLS was built to do,
 * and it is why trades outside CLS carry a risk that trades inside it do not.
 */
public record SettlementRisk(
        CurrencyPair pair,
        Money paidLeg,
        Money receivedLeg,
        LocalDate valueDate,
        boolean paymentVersusPayment) {

    public SettlementRisk {
        Objects.requireNonNull(pair, "pair");
        Objects.requireNonNull(paidLeg, "paidLeg");
        Objects.requireNonNull(receivedLeg, "receivedLeg");
        Objects.requireNonNull(valueDate, "valueDate");
    }

    /** The time zone each currency's payment system runs in. */
    public static ZoneId settlementZone(String currencyCode) {
        return switch (currencyCode) {
            case "JPY" -> ZoneId.of("Asia/Tokyo");
            case "AUD", "NZD" -> ZoneId.of("Australia/Sydney");
            // Europe/Berlin, not Europe/Frankfurt: the latter is not a tzdb identifier and
            // throws at run time rather than at compile time.
            case "EUR", "CHF" -> ZoneId.of("Europe/Berlin");
            case "GBP" -> ZoneId.of("Europe/London");
            case "BRL" -> ZoneId.of("America/Sao_Paulo");
            case "USD", "CAD" -> ZoneId.of("America/New_York");
            default -> ZoneId.of("UTC");
        };
    }

    /**
     * The exposure: everything paid away until the other leg arrives.
     *
     * <p>The full principal. A bank losing on a rate move loses a percentage; a bank caught here
     * loses everything it paid.
     */
    public Money exposure() {
        return paymentVersusPayment ? Money.zero(paidLeg.currency()) : paidLeg;
    }

    /**
     * Roughly how long the exposure lasts, from the paid leg's close to the received leg's.
     *
     * <p>A function of which currencies, not of who the counterparty is. The gap between a Tokyo
     * afternoon and a New York afternoon is the same whoever is on the other side -- and it is not
     * a constant: daylight saving moves it by an hour twice a year, and the northern and southern
     * hemispheres do not switch on the same dates. Brazil abolished its own in 2019, so the
     * BRL/USD window changed shape rather than merely shifting.
     */
    public long exposureHours() {
        if (paymentVersusPayment) {
            return 0;
        }
        ZonedDateTime paid = ZonedDateTime.of(valueDate, LocalTime.of(15, 0),
                settlementZone(paidLeg.currency().code()));
        ZonedDateTime received = ZonedDateTime.of(valueDate, LocalTime.of(15, 0),
                settlementZone(receivedLeg.currency().code()));

        long hours = java.time.Duration.between(paid, received).toHours();
        // A received leg that closes before the paid one settles the next day for this purpose:
        // the money is still outstanding overnight.
        return hours >= 0 ? hours : hours + 24;
    }

    /** Whether the two legs settle in systems that are open at the same time. */
    public boolean legsOverlap() {
        return exposureHours() <= 8;
    }

    /**
     * Whether this trade should be routed through payment-versus-payment settlement.
     *
     * <p>Anything with a real exposure window and a material amount. The judgement is the bank's,
     * and the point of computing it is that "we always use CLS where we can" is not a control until
     * something checks.
     */
    public boolean shouldUsePvp(Money materialityThreshold) {
        return !paymentVersusPayment
                && paidLeg.isGreaterThan(materialityThreshold)
                && exposureHours() > 0;
    }

    /**
     * The same trade settled payment-versus-payment.
     *
     * <p>The two legs become conditional on each other, so neither happens unless both do. This is
     * what CLS was built to do and it is the only structural answer -- netting reduces the amount
     * and does not close the window.
     */
    public SettlementRisk throughPvp() {
        return new SettlementRisk(pair, paidLeg, receivedLeg, valueDate, true);
    }

    /** What a risk report says about this trade. */
    public String assessment(Money materialityThreshold) {
        if (paymentVersusPayment) {
            return "settled payment-versus-payment: the legs are conditional on each other and the"
                    + " principal is never at risk";
        }
        if (shouldUsePvp(materialityThreshold)) {
            return exposure() + " is paid away " + exposureHours()
                    + " hours before the other leg arrives, and the exposure is the full principal"
                    + " rather than a market movement";
        }
        return exposure() + " at risk for " + exposureHours() + " hours, below the threshold";
    }

    @Override
    public String toString() {
        return "SettlementRisk[" + pair + " " + exposure() + " for " + exposureHours() + "h"
                + (paymentVersusPayment ? " (PvP)" : "") + "]";
    }
}
