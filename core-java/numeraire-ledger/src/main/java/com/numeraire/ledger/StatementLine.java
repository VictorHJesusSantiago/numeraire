package com.numeraire.ledger;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.Objects;

/**
 * One line of an account statement: a movement and the balance immediately after it.
 *
 * <p>The running balance is carried on the line rather than recomputed by whoever displays it.
 * A statement whose running balance is derived twice -- once here and once in a PDF renderer, or
 * once in a screen and once in an export -- eventually shows two different numbers for the same
 * row, and the customer is right to complain about whichever one is wrong.
 */
public record StatementLine(JournalEntry entry, Posting posting, Money runningBalance) {

    public StatementLine {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(posting, "posting");
        Objects.requireNonNull(runningBalance, "runningBalance");
    }

    public LocalDate date() {
        return entry.valueDate();
    }

    public Money amount() {
        return posting.amount();
    }

    public Side side() {
        return posting.side();
    }

    /** What the customer reads: the entry's description, or the posting's own note. */
    public String description() {
        if (posting.narrative() != null && !posting.narrative().isBlank()) {
            return posting.narrative();
        }
        return entry.description();
    }

    public boolean isReversal() {
        return entry.isReversal();
    }

    @Override
    public String toString() {
        return date() + "  " + side().code() + " " + amount()
                + "  balance " + runningBalance + "  " + description();
    }
}
