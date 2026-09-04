package com.numeraire.swift;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * MT942: the interim statement, sent during the day rather than at the end of it.
 *
 * <p>It exists because a corporate treasury cannot wait until tomorrow to know what arrived today.
 * A company deciding whether to draw on a facility at eleven in the morning needs this morning's
 * receipts, and the MT940 that settles the question arrives overnight.
 *
 * <p>Two differences from the end-of-day statement, and both follow from it being interim:
 *
 * <ul>
 *   <li><b>There is no closing balance</b>, because the day is not closed. Field 62F is absent and
 *       field 90D/90C carry the count and sum of what has moved so far. A system that treats an
 *       MT942 as an MT940 and looks for a closing balance finds none, and one that invents a
 *       closing balance from the last line reports a figure the bank never sent.
 *   <li><b>There is a floor limit.</b> Field 34F says the minimum amount reported, and movements
 *       below it are simply not in the message. A treasury reconciling an MT942 against its own
 *       records will find its small items missing, and that is correct behaviour rather than a
 *       gap -- which is why the floor is stated in the message rather than agreed offline.
 * </ul>
 */
public final class Mt942 {

    private final MtMessage message;
    private final String accountIdentification;
    private final String statementNumber;
    private final Money floorLimit;
    private final LocalDate statementDate;
    private final List<Mt940.StatementLine> lines;

    private Mt942(
            MtMessage message, String accountIdentification, String statementNumber,
            Money floorLimit, LocalDate statementDate, List<Mt940.StatementLine> lines) {
        this.message = message;
        this.accountIdentification = accountIdentification;
        this.statementNumber = statementNumber;
        this.floorLimit = floorLimit;
        this.statementDate = statementDate;
        this.lines = List.copyOf(lines);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String senderBic;
        private String receiverBic;
        private String reference;
        private String accountIdentification;
        private int statementNumber = 1;
        private Money floorLimit;
        private LocalDate statementDate;
        private final List<Mt940.StatementLine> lines = new ArrayList<>();

        public Builder from(String senderBic) {
            this.senderBic = senderBic;
            return this;
        }

        public Builder to(String receiverBic) {
            this.receiverBic = receiverBic;
            return this;
        }

        public Builder reference(String reference) {
            this.reference = reference;
            return this;
        }

        public Builder account(String identification) {
            this.accountIdentification = identification;
            return this;
        }

        public Builder statementNumber(int statementNumber) {
            this.statementNumber = statementNumber;
            return this;
        }

        /**
         * The minimum amount reported.
         *
         * <p>Stated in the message rather than agreed offline, so a treasury reconciling against
         * its own records knows why its small items are missing.
         */
        public Builder floorLimit(Money floorLimit) {
            this.floorLimit = floorLimit;
            return this;
        }

        public Builder on(LocalDate statementDate) {
            this.statementDate = statementDate;
            return this;
        }

        public Builder credit(LocalDate valueDate, Money amount, String type, String reference) {
            return line(new Mt940.StatementLine(valueDate, valueDate, true, amount, type,
                    reference, null));
        }

        public Builder debit(LocalDate valueDate, Money amount, String type, String reference) {
            return line(new Mt940.StatementLine(valueDate, valueDate, false, amount, type,
                    reference, null));
        }

        public Builder line(Mt940.StatementLine line) {
            lines.add(line);
            return this;
        }

        public Mt942 build() {
            Objects.requireNonNull(senderBic, "senderBic");
            Objects.requireNonNull(receiverBic, "receiverBic");
            Objects.requireNonNull(accountIdentification, "accountIdentification");
            Objects.requireNonNull(floorLimit, "floorLimit");
            Objects.requireNonNull(statementDate, "statementDate");

            for (Mt940.StatementLine line : lines) {
                if (line.amount().isLessThan(floorLimit)) {
                    // A line below the floor should not have been included: the floor is a promise
                    // about what the message contains, and a message that breaks it makes the
                    // floor useless for reconciliation.
                    throw new IllegalArgumentException("a line of " + line.amount()
                            + " is below the stated floor limit of " + floorLimit);
                }
            }

            MtMessage message = MtMessage.create(senderBic, receiverBic, "942", 'N')
                    .field("20", reference == null ? "INT" + statementNumber : reference)
                    .field("25", accountIdentification)
                    .field("28C", String.valueOf(statementNumber));

            return new Mt942(message, accountIdentification, String.valueOf(statementNumber),
                    floorLimit, statementDate, lines);
        }
    }

    // ------------------------------------------------------------------ the totals

    /** Field 90D: the count and sum of debits so far. */
    public Summary debits() {
        return summarise(false);
    }

    /** Field 90C: the count and sum of credits so far. */
    public Summary credits() {
        return summarise(true);
    }

    private Summary summarise(boolean credit) {
        int count = 0;
        Money total = Money.zero(floorLimit.currency());
        for (Mt940.StatementLine line : lines) {
            if (line.credit() == credit) {
                count++;
                total = total.plus(line.amount());
            }
        }
        return new Summary(count, total);
    }

    /** What a 90C or 90D field carries. */
    public record Summary(int count, Money total) {
    }

    /**
     * The net movement so far.
     *
     * <p>Not a balance. The day is not closed, and adding this to yesterday's closing balance gives
     * a figure that omits everything below the floor limit.
     */
    public Money netMovement() {
        return credits().total().minus(debits().total());
    }

    /**
     * Whether this message can produce a closing balance.
     *
     * <p>It cannot, and the method exists to say so. A system that invents one from the last line
     * reports a figure the bank never sent.
     */
    public boolean hasClosingBalance() {
        return false;
    }

    public Money floorLimit() {
        return floorLimit;
    }

    public List<Mt940.StatementLine> lines() {
        return lines;
    }

    public String accountIdentification() {
        return accountIdentification;
    }

    public LocalDate statementDate() {
        return statementDate;
    }

    /** Renders the interim statement: no 60F, no 62F, a 34F floor and 90C/90D summaries. */
    public String render() {
        MtMessage rendered = MtMessage.create(
                        message.senderBic(), message.receiverBic(), "942", 'N')
                .field("20", message.requireField("20"))
                .field("25", accountIdentification)
                .field("28C", statementNumber)
                .field("34F", floorLimit.currency().code()
                        + new SwiftAmount(floorLimit).format())
                .field("13D", String.format("%02d%02d%02d",
                        statementDate.getYear() % 100, statementDate.getMonthValue(),
                        statementDate.getDayOfMonth()) + "1200+0000");

        for (Mt940.StatementLine line : lines) {
            rendered.add("61", Mt940.formatLine(line));
        }

        rendered.add("90D", debits().count() + floorLimit.currency().code()
                + new SwiftAmount(debits().total()).format());
        rendered.add("90C", credits().count() + floorLimit.currency().code()
                + new SwiftAmount(credits().total()).format());

        return rendered.render();
    }

    public Optional<String> reference() {
        return message.field("20");
    }

    @Override
    public String toString() {
        return "MT942 " + accountIdentification + " " + statementDate
                + ": " + lines.size() + " movements above " + floorLimit;
    }
}
