package com.numeraire.spb;

import com.numeraire.common.time.BusinessCalendar;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

/**
 * When a TED actually settles, which is not when the customer pressed send.
 *
 * <p>The STR -- the reserve transfer system the Brazilian central bank runs -- is open on business
 * days between 06:30 and 17:00. A TED submitted inside that window settles the same day and is
 * final on arrival; one submitted after it settles on the next business day, and "next business
 * day" is a question about the holiday calendar rather than about the clock.
 *
 * <p>That distinction produces the complaint every Brazilian bank receives: a customer sends money
 * at 17:05 on the Friday before Carnival and it arrives on the Wednesday. Nothing failed. The STR
 * was closed, Monday and Tuesday were holidays, and the money moved at the first moment it could.
 *
 * <p>The banks' own cut-offs are earlier than the STR's, because they need time to process. That is
 * why a bank advertising a 17:00 cut-off stops accepting TEDs at 16:30: the published time is the
 * bank's, the real one is the system's, and a payment accepted at 16:59 that misses the STR is the
 * bank's problem rather than the customer's.
 */
public record SettlementWindow(
        LocalTime opens, LocalTime closes, BusinessCalendar calendar, String name) {

    /** The STR's own hours. */
    public static final LocalTime STR_OPENS = LocalTime.of(6, 30);
    public static final LocalTime STR_CLOSES = LocalTime.of(17, 0);

    public SettlementWindow {
        Objects.requireNonNull(opens, "opens");
        Objects.requireNonNull(closes, "closes");
        Objects.requireNonNull(calendar, "calendar");
        if (!opens.isBefore(closes)) {
            throw new IllegalArgumentException(
                    "a settlement window opens before it closes: " + opens + " to " + closes);
        }
    }

    /** The STR, for the years the calendar covers. */
    public static SettlementWindow str(int fromYear, int toYear) {
        return new SettlementWindow(STR_OPENS, STR_CLOSES,
                BusinessCalendar.brazil(fromYear, toYear), "STR");
    }

    /**
     * A bank's own cut-off, earlier than the system's.
     *
     * <p>The gap is processing time, and it is the bank's to manage: a payment accepted at 16:59
     * that misses the STR is the bank's problem rather than the customer's.
     */
    public SettlementWindow withCutOff(LocalTime cutOff) {
        if (cutOff.isAfter(closes)) {
            throw new IllegalArgumentException(
                    "a bank's cut-off cannot be later than the system's close of " + closes);
        }
        return new SettlementWindow(opens, cutOff, calendar, name + " cut-off");
    }

    /** Whether a payment submitted at this moment settles today. */
    public boolean settlesSameDay(LocalDateTime submittedAt) {
        LocalDate date = submittedAt.toLocalDate();
        if (!calendar.isBusinessDay(date)) {
            return false;
        }
        LocalTime time = submittedAt.toLocalTime();
        return !time.isBefore(opens) && !time.isAfter(closes);
    }

    /**
     * The date a payment submitted at this moment settles on.
     *
     * <p>Before the window opens on a business day it still settles today -- the payment waits for
     * the system to open rather than for the next day.
     */
    public LocalDate settlementDate(LocalDateTime submittedAt) {
        LocalDate date = submittedAt.toLocalDate();

        if (calendar.isBusinessDay(date) && !submittedAt.toLocalTime().isAfter(closes)) {
            return date;
        }
        return calendar.nextBusinessDay(date);
    }

    /** How long the money waits before it moves. */
    public java.time.Duration delayFor(LocalDateTime submittedAt) {
        LocalDate settles = settlementDate(submittedAt);
        LocalDateTime moves = settles.equals(submittedAt.toLocalDate())
                        && !submittedAt.toLocalTime().isBefore(opens)
                ? submittedAt
                : LocalDateTime.of(settles, opens);
        return java.time.Duration.between(submittedAt, moves);
    }

    /** The next moment the system is open. */
    public LocalDateTime nextOpening(LocalDateTime from) {
        LocalDate date = from.toLocalDate();
        if (calendar.isBusinessDay(date) && from.toLocalTime().isBefore(opens)) {
            return LocalDateTime.of(date, opens);
        }
        if (calendar.isBusinessDay(date)
                && !from.toLocalTime().isAfter(closes)) {
            return from;
        }
        return LocalDateTime.of(calendar.nextBusinessDay(date), opens);
    }

    /** Whether the system is open at this moment. */
    public boolean isOpenAt(LocalDateTime moment) {
        return settlesSameDay(moment);
    }

    @Override
    public String toString() {
        return name + " " + opens + "-" + closes + " on " + calendar.name();
    }
}
