package com.numeraire.pix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.pix.charge.PixCharge;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PixChargeTest {

    private static final LocalDate DUE = LocalDate.of(2026, 3, 10);

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static PixCharge charge() {
        return PixCharge.of("TXID-0001", brl("1000.00"), DUE)
                .withFine(PixCharge.Fine.percent("2"))
                .withInterest(PixCharge.Interest.simple("1"));
    }

    @Test
    @DisplayName("paying on the due date is paying on time")
    void dueDateIsNotLate() {
        // Counting the due date as a day late is the commonest arithmetic error in Brazilian
        // billing.
        PixCharge.Settlement onTime = charge().settlementOn(DUE);

        assertEquals(0, onTime.daysLate());
        assertFalse(onTime.isLate());
        assertEquals(brl("1000.00"), onTime.total());
        assertEquals(Money.zero(Currencies.BRL), onTime.fine());
        assertEquals(Money.zero(Currencies.BRL), onTime.interest());
    }

    @Test
    @DisplayName("the fine is charged once, whatever the delay")
    void fineIsChargedOnce() {
        // Applying it per day turns a month's delay into a 60 percent penalty and is illegal.
        PixCharge.Settlement oneDay = charge().settlementOn(DUE.plusDays(1));
        PixCharge.Settlement thirtyDays = charge().settlementOn(DUE.plusDays(30));

        assertEquals(brl("20.00"), oneDay.fine());
        assertEquals(brl("20.00"), thirtyDays.fine(), "the same fine after a month");
    }

    @Test
    @DisplayName("interest accrues daily from a monthly rate")
    void interestIsDaily() {
        // One percent a month over thirty days is one percent; over one day it is a thirtieth.
        PixCharge.Settlement oneDay = charge().settlementOn(DUE.plusDays(1));
        PixCharge.Settlement thirtyDays = charge().settlementOn(DUE.plusDays(30));

        assertEquals(brl("0.33"), oneDay.interest());
        assertEquals(brl("10.00"), thirtyDays.interest());
    }

    @Test
    @DisplayName("a month late is the principal plus the fine plus a month's interest")
    void aMonthLate() {
        PixCharge.Settlement settlement = charge().settlementOn(DUE.plusDays(30));

        assertEquals(brl("1000.00"), settlement.principal());
        assertEquals(brl("20.00"), settlement.fine());
        assertEquals(brl("10.00"), settlement.interest());
        assertEquals(brl("1030.00"), settlement.total());
    }

    @Test
    @DisplayName("compound interest grows faster than simple, and the difference is visible")
    void compoundAgainstSimple() {
        PixCharge simple = PixCharge.of("T", brl("1000.00"), DUE)
                .withInterest(PixCharge.Interest.simple("10"));
        PixCharge compound = PixCharge.of("T", brl("1000.00"), DUE)
                .withInterest(PixCharge.Interest.compound("10"));

        Money afterAYear = simple.settlementOn(DUE.plusDays(360)).total();
        Money compounded = compound.settlementOn(DUE.plusDays(360)).total();

        assertTrue(compounded.isGreaterThan(afterAYear));
    }

    @Test
    @DisplayName("a fine above two percent is refused, because it is not collectable")
    void consumerFineCap() {
        // The Código de Defesa do Consumidor says two percent, and a system that lets a biller set
        // ten produces charges that cannot be collected.
        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                () -> PixCharge.Fine.percent("10"));
        assertTrue(refusal.getMessage().contains("not\n"
                .strip().isEmpty() ? "capped at 2 percent" : "capped at 2 percent"),
                refusal.getMessage());

        PixCharge.Fine.percent("2");
    }

    @Test
    @DisplayName("a fixed fine is an amount rather than a rate")
    void fixedFine() {
        PixCharge withFixed = PixCharge.of("T", brl("1000.00"), DUE)
                .withFine(PixCharge.Fine.fixed(brl("15.00")));

        assertEquals(brl("15.00"), withFixed.settlementOn(DUE.plusDays(5)).fine());
        assertEquals(Money.zero(Currencies.BRL), withFixed.settlementOn(DUE).fine());
    }

    @Test
    @DisplayName("a discount applies only up to its own deadline")
    void discountWindow() {
        PixCharge discounted = PixCharge.of("T", brl("1000.00"), DUE)
                .withDiscount(PixCharge.Discount.percentUntil("5", DUE.minusDays(5)));

        assertEquals(brl("50.00"), discounted.settlementOn(DUE.minusDays(10)).discount());
        assertEquals(brl("50.00"), discounted.settlementOn(DUE.minusDays(5)).discount());
        assertEquals(Money.zero(Currencies.BRL),
                discounted.settlementOn(DUE.minusDays(4)).discount());

        assertEquals(brl("950.00"), discounted.settlementOn(DUE.minusDays(10)).total());
        assertTrue(discounted.settlementOn(DUE.minusDays(10)).hasDiscount());
    }

    @Test
    @DisplayName("the charge expires and stops being payable")
    void expiry() {
        PixCharge shortLived = charge().validFor(10);

        assertEquals(DUE.plusDays(10), shortLived.expiresOn());
        assertFalse(shortLived.isExpiredOn(DUE.plusDays(10)));
        assertTrue(shortLived.isExpiredOn(DUE.plusDays(11)));
    }

    @Test
    @DisplayName("with no fine, interest or discount the amount never changes")
    void plainCharge() {
        PixCharge plain = PixCharge.of("T", brl("1000.00"), DUE);

        assertEquals(brl("1000.00"), plain.settlementOn(DUE.minusDays(30)).total());
        assertEquals(brl("1000.00"), plain.settlementOn(DUE).total());
        assertEquals(brl("1000.00"), plain.settlementOn(DUE.plusDays(90)).total());
        assertTrue(plain.discountDeadline().isEmpty());
    }

    @Test
    @DisplayName("a charge is a positive amount")
    void refusesNonPositive() {
        assertThrows(IllegalArgumentException.class,
                () -> PixCharge.of("T", Money.zero(Currencies.BRL), DUE));
    }
}
