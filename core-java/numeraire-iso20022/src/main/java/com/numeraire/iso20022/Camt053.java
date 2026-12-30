package com.numeraire.iso20022;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import com.numeraire.iso20022.xml.XmlElement;
import com.numeraire.iso20022.xml.XmlParser;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * camt.053: the bank-to-customer statement, and the successor to the MT940.
 *
 * <p>It carries the same invariant and it is worth stating in the same words: <b>the closing
 * balance must equal the opening balance plus every entry</b>. A statement that does not add up
 * cannot be reconciled against, and a reconciliation run on one attributes the difference to
 * whichever invoice happened to be open.
 *
 * <p>What camt.053 adds over the MT940 is structure rather than arithmetic. The balances are typed
 * -- {@code OPBD} opening booked, {@code CLBD} closing booked, {@code CLAV} closing available --
 * and the difference between the last two is real money: the closing booked balance includes
 * entries that have not cleared, and the available one does not. Reading CLBD where CLAV was meant
 * shows a customer money they cannot yet spend.
 *
 * <p>Each entry also separates its booking date from its value date. The booking date is when the
 * bank recorded it and the value date is when it counts for interest, and they differ routinely --
 * a Friday transfer booked Monday has Friday's value date. Sorting a statement by the wrong one
 * produces a running balance that does not match the bank's.
 */
public record Camt053(
        String messageId,
        Instant createdAt,
        String statementId,
        String accountIdentification,
        CurrencyUnit currency,
        Money openingBalance,
        LocalDate openingDate,
        List<Entry> entries) {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:camt.053.001.08";

    /** One movement on the account. */
    public record Entry(
            String reference,
            Money amount,
            boolean credit,
            LocalDate bookingDate,
            LocalDate valueDate,
            String bankTransactionCode,
            String additionalInformation) {

        public Entry {
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(bookingDate, "bookingDate");
            Objects.requireNonNull(valueDate, "valueDate");
            if (!amount.isPositive()) {
                throw new IllegalArgumentException(
                        "an entry amount is positive and CdtDbtInd carries the direction: " + amount);
            }
        }

        /** The effect on the balance. */
        public Money signedAmount() {
            return credit ? amount : amount.negated();
        }

        /** The indicator the wire carries: CRDT or DBIT. */
        public String creditDebitIndicator() {
            return credit ? "CRDT" : "DBIT";
        }

        /** Whether the money counted before it was recorded, which is normal and not an error. */
        public boolean isBackValued() {
            return valueDate.isBefore(bookingDate);
        }
    }

    public Camt053 {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(statementId, "statementId");
        Objects.requireNonNull(accountIdentification, "accountIdentification");
        Objects.requireNonNull(openingBalance, "openingBalance");
        entries = List.copyOf(entries);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String messageId = "CAMT-" + System.nanoTime();
        private Instant createdAt = Instant.now();
        private String statementId = "1";
        private String accountIdentification;
        private Money openingBalance;
        private LocalDate openingDate;
        private final List<Entry> entries = new ArrayList<>();

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder statementId(String statementId) {
            this.statementId = statementId;
            return this;
        }

        public Builder account(String iban) {
            this.accountIdentification = iban;
            return this;
        }

        public Builder opening(Money balance, LocalDate date) {
            this.openingBalance = balance;
            this.openingDate = date;
            return this;
        }

        public Builder credit(
                String reference, Money amount, LocalDate bookingDate, LocalDate valueDate,
                String code, String information) {
            entries.add(new Entry(reference, amount, true, bookingDate, valueDate, code,
                    information));
            return this;
        }

        public Builder debit(
                String reference, Money amount, LocalDate bookingDate, LocalDate valueDate,
                String code, String information) {
            entries.add(new Entry(reference, amount, false, bookingDate, valueDate, code,
                    information));
            return this;
        }

        public Camt053 build() {
            Objects.requireNonNull(accountIdentification, "accountIdentification");
            Objects.requireNonNull(openingBalance, "openingBalance");
            Objects.requireNonNull(openingDate, "openingDate");
            return new Camt053(messageId, createdAt, statementId, accountIdentification,
                    openingBalance.currency(), openingBalance, openingDate, entries);
        }
    }

    // ------------------------------------------------------------------ the invariant

    /** The closing booked balance: the opening balance plus every entry. Derived, never stored. */
    public Money closingBalance() {
        Money balance = openingBalance;
        for (Entry entry : entries) {
            balance = balance.plus(entry.signedAmount());
        }
        return balance;
    }

    public LocalDate closingDate() {
        return entries.isEmpty()
                ? openingDate
                : entries.get(entries.size() - 1).bookingDate();
    }

    public Money totalCredits() {
        Money total = Money.zero(currency);
        for (Entry entry : entries) {
            if (entry.credit()) {
                total = total.plus(entry.amount());
            }
        }
        return total;
    }

    public Money totalDebits() {
        Money total = Money.zero(currency);
        for (Entry entry : entries) {
            if (!entry.credit()) {
                total = total.plus(entry.amount());
            }
        }
        return total;
    }

    /** The entries whose value date precedes their booking date. */
    public List<Entry> backValued() {
        return entries.stream().filter(Entry::isBackValued).toList();
    }

    // ------------------------------------------------------------------ the wire

    public XmlElement toXml() {
        List<XmlElement> statement = new ArrayList<>();
        statement.add(XmlElement.of("Id", statementId));
        statement.add(XmlElement.of("CreDtTm", createdAt.toString()));
        statement.add(XmlElement.parent("Acct",
                XmlElement.parent("Id", XmlElement.of("IBAN", accountIdentification)),
                XmlElement.of("Ccy", currency.code())));

        statement.add(balanceElement("OPBD", openingBalance, openingDate));
        statement.add(balanceElement("CLBD", closingBalance(), closingDate()));

        for (Entry entry : entries) {
            List<XmlElement> element = new ArrayList<>();
            if (entry.reference() != null) {
                element.add(XmlElement.of("NtryRef", entry.reference()));
            }
            element.add(XmlElement.of("Amt", entry.amount().toDecimal().toPlainString(),
                    "Ccy", entry.amount().currency().code()));
            element.add(XmlElement.of("CdtDbtInd", entry.creditDebitIndicator()));
            element.add(XmlElement.of("Sts", "BOOK"));
            element.add(XmlElement.parent("BookgDt",
                    XmlElement.of("Dt", entry.bookingDate().toString())));
            element.add(XmlElement.parent("ValDt",
                    XmlElement.of("Dt", entry.valueDate().toString())));
            if (entry.bankTransactionCode() != null) {
                element.add(XmlElement.parent("BkTxCd",
                        XmlElement.parent("Prtry", XmlElement.of("Cd", entry.bankTransactionCode()))));
            }
            if (entry.additionalInformation() != null) {
                element.add(XmlElement.of("AddtlNtryInf", entry.additionalInformation()));
            }
            statement.add(XmlElement.parent("Ntry", element));
        }

        XmlElement body = XmlElement.parent("BkToCstmrStmt",
                XmlElement.parent("GrpHdr",
                        XmlElement.of("MsgId", messageId),
                        XmlElement.of("CreDtTm", createdAt.toString())),
                XmlElement.parent("Stmt", statement));

        return new XmlElement("Document", java.util.Map.of("xmlns", NAMESPACE), null,
                List.of(body));
    }

    private static XmlElement balanceElement(String code, Money amount, LocalDate date) {
        Money magnitude = amount.isNegative() ? amount.negated() : amount;
        return XmlElement.parent("Bal",
                XmlElement.parent("Tp",
                        XmlElement.parent("CdOrPrtry", XmlElement.of("Cd", code))),
                XmlElement.of("Amt", magnitude.toDecimal().toPlainString(),
                        "Ccy", amount.currency().code()),
                XmlElement.of("CdtDbtInd", amount.isNegative() ? "DBIT" : "CRDT"),
                XmlElement.parent("Dt", XmlElement.of("Dt", date.toString())));
    }

    public String render() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml().render();
    }

    /**
     * Reads a statement back and checks that it adds up.
     *
     * @throws IllegalArgumentException if the declared closing balance does not equal the opening
     *     balance plus the entries
     */
    public static Camt053 parse(String xml) {
        XmlElement document = XmlParser.parse(xml, NAMESPACE);
        XmlElement body = document.child("BkToCstmrStmt").orElseThrow(
                () -> new IllegalArgumentException("not a camt.053: no BkToCstmrStmt element"));
        XmlElement header = body.child("GrpHdr").orElseThrow(
                () -> new IllegalArgumentException("a camt.053 needs a group header"));
        XmlElement statement = body.child("Stmt").orElseThrow(
                () -> new IllegalArgumentException("a camt.053 needs a statement"));

        CurrencyUnit currency = Currencies.of(statement.requireTextAt("Acct", "Ccy"));

        Balance opening = findBalance(statement, "OPBD", currency);
        Balance closing = findBalance(statement, "CLBD", currency);

        List<Entry> entries = new ArrayList<>();
        for (XmlElement element : statement.childrenNamed("Ntry")) {
            XmlElement amount = element.child("Amt").orElseThrow(
                    () -> new IllegalArgumentException("an entry with no amount"));
            String entryCurrency = amount.attribute("Ccy").orElseThrow(
                    () -> new IllegalArgumentException(
                            "an entry amount carries no Ccy attribute; an amount without its "
                                    + "currency is a number, not money"));

            entries.add(new Entry(
                    element.textAt("NtryRef").orElse(null),
                    Money.of(new BigDecimal(amount.text()), Currencies.of(entryCurrency)),
                    "CRDT".equals(element.requireTextAt("CdtDbtInd")),
                    LocalDate.parse(element.requireTextAt("BookgDt", "Dt")),
                    LocalDate.parse(element.requireTextAt("ValDt", "Dt")),
                    element.textAt("BkTxCd", "Prtry", "Cd").orElse(null),
                    element.textAt("AddtlNtryInf").orElse(null)));
        }

        Money computed = opening.amount();
        for (Entry entry : entries) {
            computed = computed.plus(entry.signedAmount());
        }
        if (!computed.equals(closing.amount())) {
            throw new IllegalArgumentException(
                    "the statement does not add up: it opens at " + opening.amount()
                            + ", the entries come to " + computed + ", and it declares a close of "
                            + closing.amount()
                            + ". A reconciliation run against this would attribute the difference "
                            + "to whichever invoice happened to be open");
        }

        return new Camt053(
                header.requireTextAt("MsgId"),
                Instant.parse(header.requireTextAt("CreDtTm")),
                statement.requireTextAt("Id"),
                statement.requireTextAt("Acct", "Id", "IBAN"),
                currency,
                opening.amount(),
                opening.date(),
                entries);
    }

    private record Balance(Money amount, LocalDate date) {
    }

    /** Finds a typed balance. A statement missing its opening or closing balance is unusable. */
    private static Balance findBalance(XmlElement statement, String code, CurrencyUnit currency) {
        for (XmlElement balance : statement.childrenNamed("Bal")) {
            if (!code.equals(balance.textAt("Tp", "CdOrPrtry", "Cd").orElse(null))) {
                continue;
            }
            XmlElement amount = balance.child("Amt").orElseThrow(
                    () -> new IllegalArgumentException("a balance with no amount"));
            Money magnitude = Money.of(new BigDecimal(amount.text()), currency);
            boolean debit = "DBIT".equals(balance.textAt("CdtDbtInd").orElse("CRDT"));

            return new Balance(
                    debit ? magnitude.negated() : magnitude,
                    LocalDate.parse(balance.requireTextAt("Dt", "Dt")));
        }
        throw new IllegalArgumentException("the statement has no " + code + " balance");
    }

    @Override
    public String toString() {
        return "camt.053 " + accountIdentification + " " + statementId
                + ": " + openingBalance + " -> " + closingBalance()
                + " over " + entries.size() + " entries";
    }
}
