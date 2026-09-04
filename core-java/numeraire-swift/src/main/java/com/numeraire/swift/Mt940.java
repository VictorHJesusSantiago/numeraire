package com.numeraire.swift;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * MT940: the end-of-day statement a bank sends its corporate customers.
 *
 * <p>It is how a company's treasury system learns what happened on its accounts overnight, and it
 * is the input to every automatic reconciliation in the world. That gives it one property no other
 * MT has: <b>it must add up</b>. The closing balance in field 62F has to equal the opening balance
 * in 60F plus every line between them, and a statement that does not is rejected -- because a
 * reconciliation run against it would silently attribute the discrepancy to whichever invoice
 * happened to be open.
 *
 * <p>That check is the whole value of the format and it is enforced here on both sides: a statement
 * cannot be built that does not balance, and one that is parsed is verified before it is returned.
 *
 * <p>The other trap is the debit-credit mark. Balances and lines both carry a single character, C
 * or D, and the amount is always positive -- so the sign lives in the mark and nowhere else.
 * Reading the amount without the mark gives a statement in which every withdrawal is a deposit,
 * which reconciles to exactly twice the error.
 */
public final class Mt940 {

    private final MtMessage message;
    private final String accountIdentification;
    private final String statementNumber;
    private final Money openingBalance;
    private final LocalDate openingDate;
    private final List<StatementLine> lines;

    private Mt940(
            MtMessage message, String accountIdentification, String statementNumber,
            Money openingBalance, LocalDate openingDate, List<StatementLine> lines) {
        this.message = message;
        this.accountIdentification = accountIdentification;
        this.statementNumber = statementNumber;
        this.openingBalance = openingBalance;
        this.openingDate = openingDate;
        this.lines = List.copyOf(lines);
    }

    /**
     * One movement on the account.
     *
     * <p>The amount is positive and the side carries the direction, the same rule the ledger
     * follows. The transaction type is the four-character code beginning with N that tells a
     * reconciliation engine what kind of movement it was -- NTRF a transfer, NCHK a cheque, NCHG a
     * charge -- and it is what lets bank fees be recognised without reading the free text.
     */
    public record StatementLine(
            LocalDate valueDate,
            LocalDate entryDate,
            boolean credit,
            Money amount,
            String transactionType,
            String reference,
            String information) {

        public StatementLine {
            Objects.requireNonNull(valueDate, "valueDate");
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(transactionType, "transactionType");
            if (!amount.isPositive()) {
                throw new IllegalArgumentException(
                        "a statement line is a positive amount and the mark carries the direction: "
                                + amount);
            }
        }

        /** The effect on the balance: positive for a credit, negative for a debit. */
        public Money signedAmount() {
            return credit ? amount : amount.negated();
        }

        /** The single character the wire carries. */
        public String mark() {
            return credit ? "C" : "D";
        }
    }

    // ------------------------------------------------------------------ building

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String senderBic;
        private String receiverBic;
        private String reference;
        private String accountIdentification;
        private int statementNumber = 1;
        private int sequenceNumber = 1;
        private Money openingBalance;
        private LocalDate openingDate;
        private final List<StatementLine> lines = new ArrayList<>();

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

        /** Field 25: the account this statement is for. */
        public Builder account(String identification) {
            this.accountIdentification = identification;
            return this;
        }

        /**
         * Field 28C: the statement number and the page within it.
         *
         * <p>Sequential, and gaps matter. A treasury system that receives statement 47 after 45 has
         * missed a day's movements, and the only way it can know is that the number skipped.
         */
        public Builder statementNumber(int statementNumber, int sequenceNumber) {
            this.statementNumber = statementNumber;
            this.sequenceNumber = sequenceNumber;
            return this;
        }

        /** Field 60F: where the account stood when the period opened. */
        public Builder opening(Money balance, LocalDate date) {
            this.openingBalance = balance;
            this.openingDate = date;
            return this;
        }

        public Builder credit(
                LocalDate valueDate, Money amount, String transactionType, String reference,
                String information) {
            lines.add(new StatementLine(valueDate, valueDate, true, amount, transactionType,
                    reference, information));
            return this;
        }

        public Builder debit(
                LocalDate valueDate, Money amount, String transactionType, String reference,
                String information) {
            lines.add(new StatementLine(valueDate, valueDate, false, amount, transactionType,
                    reference, information));
            return this;
        }

        public Builder line(StatementLine line) {
            lines.add(line);
            return this;
        }

        public Mt940 build() {
            Objects.requireNonNull(senderBic, "senderBic");
            Objects.requireNonNull(receiverBic, "receiverBic");
            Objects.requireNonNull(accountIdentification, "accountIdentification");
            Objects.requireNonNull(openingBalance, "openingBalance");
            Objects.requireNonNull(openingDate, "openingDate");

            MtMessage message = MtMessage.create(senderBic, receiverBic, "940", 'N')
                    .field("20", reference == null ? "STMT" + statementNumber : reference)
                    .field("25", accountIdentification)
                    .field("28C", statementNumber + "/" + sequenceNumber);

            return new Mt940(message, accountIdentification,
                    statementNumber + "/" + sequenceNumber, openingBalance, openingDate, lines);
        }
    }

    // ------------------------------------------------------------------ the invariant

    /**
     * The closing balance: the opening balance plus every line.
     *
     * <p>Derived, never stored. A closing balance carried alongside the lines is a second source of
     * truth, and the whole point of the statement is that the two agree.
     */
    public Money closingBalance() {
        Money balance = openingBalance;
        for (StatementLine line : lines) {
            balance = balance.plus(line.signedAmount());
        }
        return balance;
    }

    /** The date the statement closes: the last movement's, or the opening date if there were none. */
    public LocalDate closingDate() {
        return lines.isEmpty() ? openingDate : lines.get(lines.size() - 1).valueDate();
    }

    public Money openingBalance() {
        return openingBalance;
    }

    public List<StatementLine> lines() {
        return lines;
    }

    public String accountIdentification() {
        return accountIdentification;
    }

    public String statementNumber() {
        return statementNumber;
    }

    public Money totalCredits() {
        Money total = Money.zero(openingBalance.currency());
        for (StatementLine line : lines) {
            if (line.credit()) {
                total = total.plus(line.amount());
            }
        }
        return total;
    }

    public Money totalDebits() {
        Money total = Money.zero(openingBalance.currency());
        for (StatementLine line : lines) {
            if (!line.credit()) {
                total = total.plus(line.amount());
            }
        }
        return total;
    }

    // ------------------------------------------------------------------ the wire

    /**
     * Renders the statement in the MT block format.
     *
     * <p>Each movement is its own :61:, followed by its own :86: where there is one. They are
     * appended rather than set, because a statement of forty movements has forty of each and a
     * representation that keeps only the last has one.
     */
    public String render() {
        MtMessage rendered = MtMessage.create(
                        message.senderBic(), message.receiverBic(), "940", 'N')
                .field("20", message.requireField("20"))
                .field("25", accountIdentification)
                .field("28C", statementNumber)
                .field("60F", balanceField(openingBalance, openingDate));

        for (StatementLine line : lines) {
            rendered.add("61", formatLine(line));
            if (line.information() != null && !line.information().isBlank()) {
                rendered.add("86", line.information());
            }
        }
        rendered.add("62F", balanceField(closingBalance(), closingDate()));
        return rendered.render();
    }

    /** A balance field: the mark, the date, the currency and the amount. */
    static String balanceField(Money balance, LocalDate date) {
        Money magnitude = balance.isNegative() ? balance.negated() : balance;
        return (balance.isNegative() ? "D" : "C")
                + String.format("%02d%02d%02d",
                        date.getYear() % 100, date.getMonthValue(), date.getDayOfMonth())
                + balance.currency().code()
                + new SwiftAmount(magnitude).format();
    }

    /** Field 61: value date, entry date, mark, amount, type and reference. */
    static String formatLine(StatementLine line) {
        return String.format("%02d%02d%02d",
                        line.valueDate().getYear() % 100,
                        line.valueDate().getMonthValue(),
                        line.valueDate().getDayOfMonth())
                + String.format("%02d%02d",
                        line.entryDate().getMonthValue(), line.entryDate().getDayOfMonth())
                + line.mark()
                + new SwiftAmount(line.amount()).format()
                + line.transactionType()
                + (line.reference() == null ? "NONREF" : line.reference());
    }

    /** Reads a balance field back. */
    static ParsedBalance parseBalance(String field) {
        boolean credit = field.charAt(0) == 'C';
        int year = 2000 + Integer.parseInt(field.substring(1, 3));
        int month = Integer.parseInt(field.substring(3, 5));
        int day = Integer.parseInt(field.substring(5, 7));
        CurrencyUnit currency = Currencies.of(field.substring(7, 10));
        Money magnitude = SwiftAmount.parse(field.substring(10), currency).money();

        return new ParsedBalance(
                credit ? magnitude : magnitude.negated(), LocalDate.of(year, month, day));
    }

    /** What a 60F or 62F field carries. */
    public record ParsedBalance(Money balance, LocalDate date) {
    }

    /**
     * Reads a statement back and checks that it adds up.
     *
     * @throws IllegalArgumentException if the closing balance does not equal the opening balance
     *     plus the lines
     */
    public static Mt940 parse(String raw) {
        MtMessage message = MtMessage.parse(raw);
        if (!"940".equals(message.messageType())) {
            throw new IllegalArgumentException(
                    "not an MT940: the application header says " + message.messageType());
        }

        ParsedBalance opening = parseBalance(message.requireField("60F"));
        ParsedBalance closing = parseBalance(message.requireField("62F"));
        CurrencyUnit currency = opening.balance().currency();

        // Read in order, so each :86: attaches to the :61: it follows rather than to whichever
        // line the map happened to keep.
        List<StatementLine> lines = new ArrayList<>();
        for (String[] entry : message.orderedFields()) {
            if (entry[0].equals("61")) {
                lines.add(parseLine(entry[1], currency));
            } else if (entry[0].equals("86") && !lines.isEmpty()) {
                StatementLine last = lines.remove(lines.size() - 1);
                lines.add(new StatementLine(last.valueDate(), last.entryDate(), last.credit(),
                        last.amount(), last.transactionType(), last.reference(), entry[1]));
            }
        }

        Money computed = opening.balance();
        for (StatementLine line : lines) {
            computed = computed.plus(line.signedAmount());
        }
        if (!computed.equals(closing.balance())) {
            throw new IllegalArgumentException(
                    "the statement does not add up: it opens at " + opening.balance()
                            + ", the lines come to " + computed + ", and it declares a close of "
                            + closing.balance()
                            + ". A reconciliation run against this would attribute the difference "
                            + "to whichever invoice happened to be open");
        }

        Mt940 statement = new Mt940(message, message.requireField("25"),
                message.requireField("28C"), opening.balance(), opening.date(), lines);
        return statement;
    }

    private static StatementLine parseLine(String field, CurrencyUnit currency) {
        int year = 2000 + Integer.parseInt(field.substring(0, 2));
        LocalDate valueDate = LocalDate.of(year,
                Integer.parseInt(field.substring(2, 4)), Integer.parseInt(field.substring(4, 6)));
        LocalDate entryDate = LocalDate.of(year,
                Integer.parseInt(field.substring(6, 8)), Integer.parseInt(field.substring(8, 10)));

        boolean credit = field.charAt(10) == 'C';
        int typeAt = field.indexOf('N', 11);
        if (typeAt < 0) {
            throw new IllegalArgumentException("no transaction type in statement line: " + field);
        }

        Money amount = SwiftAmount.parse(field.substring(11, typeAt), currency).money();
        String transactionType = field.substring(typeAt, Math.min(typeAt + 4, field.length()));
        String reference = field.length() > typeAt + 4 ? field.substring(typeAt + 4) : "NONREF";

        return new StatementLine(valueDate, entryDate, credit, amount, transactionType,
                reference, null);
    }

    @Override
    public String toString() {
        return "MT940 " + accountIdentification + " " + statementNumber
                + ": " + openingBalance + " -> " + closingBalance()
                + " over " + lines.size() + " lines";
    }
}
