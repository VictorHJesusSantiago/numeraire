package com.numeraire.ach;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SameDayTest {

    private static Money usd(String amount) {
        return Money.of(amount, Currencies.USD);
    }

    @Test
    @DisplayName("the window an entry falls into decides when it settles")
    void windows() {
        assertEquals(SameDay.Window.FIRST, SameDay.windowFor(LocalTime.of(9, 0)).orElseThrow());
        assertEquals(SameDay.Window.FIRST, SameDay.windowFor(LocalTime.of(10, 30)).orElseThrow());
        assertEquals(SameDay.Window.SECOND, SameDay.windowFor(LocalTime.of(10, 31)).orElseThrow());
        assertEquals(SameDay.Window.THIRD, SameDay.windowFor(LocalTime.of(16, 45)).orElseThrow());

        assertEquals(LocalTime.of(13, 0),
                SameDay.settlementTime(LocalTime.of(9, 0)).orElseThrow());
        assertEquals(LocalTime.of(17, 0),
                SameDay.settlementTime(LocalTime.of(14, 0)).orElseThrow());
    }

    @Test
    @DisplayName("after the last deadline it is not same-day at all")
    void afterTheLastWindow() {
        // A product promising same-day settlement without saying "if submitted before 16:45
        // Eastern" is promising something it cannot deliver after lunch on the west coast.
        assertFalse(SameDay.settlesToday(LocalTime.of(16, 46)));
        assertTrue(SameDay.windowFor(LocalTime.of(17, 0)).isEmpty());
        assertTrue(SameDay.settlementTime(LocalTime.of(18, 0)).isEmpty());

        assertTrue(SameDay.nextDayReason(LocalTime.of(17, 0)).contains("next banking day"));
    }

    @Test
    @DisplayName("an entry above the limit is rejected rather than delayed")
    void entryLimit() {
        // A payroll containing one large payment fails as a file rather than settling the small
        // ones, which is worth knowing before the file is built.
        SameDay.Eligibility refused =
                SameDay.eligibility(usd("1000000.01"), LocalTime.of(9, 0));

        assertTrue(refused.isRefused());
        assertTrue(refused.reason().contains("rejected rather than delayed"), refused.reason());
        assertTrue(refused.reason().contains("whole file fails"), refused.reason());

        assertTrue(SameDay.eligibility(usd("1000000.00"), LocalTime.of(9, 0)).eligible());
    }

    @Test
    @DisplayName("a late submission is refused for the reason that it is late")
    void lateSubmission() {
        SameDay.Eligibility refused = SameDay.eligibility(usd("100.00"), LocalTime.of(17, 30));

        assertTrue(refused.isRefused());
        assertTrue(refused.reason().contains("16:45"), refused.reason());
    }

    @Test
    @DisplayName("ACH settles in dollars, same-day included")
    void dollarsOnly() {
        assertTrue(SameDay.eligibility(Money.of("100.00", Currencies.EUR), LocalTime.of(9, 0))
                .isRefused());
    }

    @Test
    @DisplayName("the surcharge is per entry, so a large payroll costs meaningfully more")
    void surcharge() {
        // The trade, and a system that hides it surprises the customer on the invoice.
        Money perEntry = Money.ofMinor(2, Currencies.USD);

        assertEquals(usd("200.00"), SameDay.surcharge(10_000, perEntry));
        assertEquals(usd("0.00"), SameDay.surcharge(0, perEntry));
        assertThrows(IllegalArgumentException.class, () -> SameDay.surcharge(-1, perEntry));
    }

    @Test
    @DisplayName("an ordinary ACH entry has no window and no surcharge, which is the alternative")
    void theAlternative() {
        // The comparison a customer is actually making.
        assertTrue(SameDay.eligibility(usd("5000000.00"), LocalTime.of(9, 0)).isRefused(),
                "too large for same-day");
        assertTrue(ReturnCode.R01.window().days() > 0,
                "and an ordinary entry still carries the same return rules");
    }
}
