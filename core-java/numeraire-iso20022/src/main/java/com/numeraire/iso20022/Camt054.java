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
 * camt.054: a debit or credit notification, sent when the movement happens rather than at day end.
 *
 * <p>It is the intraday counterpart to camt.053 and it answers a different question. The statement
 * says what the account holds; the notification says something just arrived. A treasury waiting for
 * a customer's payment before releasing goods needs the second, and the first arrives tomorrow.
 *
 * <p><b>A notification is not a statement and cannot be reconciled against as though it were.</b>
 * It carries no balances, and there is no guarantee that every movement produces one -- a bank
 * notifies what the customer asked to be notified about, which is typically incoming payments above
 * a threshold and not fees, interest or anything the customer initiated themselves. A system that
 * builds a balance by accumulating notifications drifts from the real one, and the drift is
 * invisible until the statement arrives and disagrees.
 *
 * <p>The rule this class enforces is therefore the honest one: a notification reports entries and
 * refuses to pretend to a balance.
 */
public record Camt054(
        String messageId,
        Instant createdAt,
        String notificationId,
        String accountIdentification,
        CurrencyUnit currency,
        List<Camt053.Entry> entries) {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:camt.054.001.08";

    public Camt054 {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(notificationId, "notificationId");
        Objects.requireNonNull(accountIdentification, "accountIdentification");
        Objects.requireNonNull(currency, "currency");
        entries = List.copyOf(entries);
        if (entries.isEmpty()) {
            throw new IllegalArgumentException(
                    "a notification with no entries notifies nothing; the statement is camt.053");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String messageId = "NTFN-" + System.nanoTime();
        private Instant createdAt = Instant.now();
        private String notificationId = "1";
        private String accountIdentification;
        private CurrencyUnit currency = Currencies.EUR;
        private final List<Camt053.Entry> entries = new ArrayList<>();

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder notificationId(String notificationId) {
            this.notificationId = notificationId;
            return this;
        }

        public Builder account(String iban, CurrencyUnit currency) {
            this.accountIdentification = iban;
            this.currency = currency;
            return this;
        }

        public Builder credit(
                String reference, Money amount, LocalDate bookingDate, LocalDate valueDate,
                String code, String information) {
            entries.add(new Camt053.Entry(reference, amount, true, bookingDate, valueDate, code,
                    information));
            return this;
        }

        public Builder debit(
                String reference, Money amount, LocalDate bookingDate, LocalDate valueDate,
                String code, String information) {
            entries.add(new Camt053.Entry(reference, amount, false, bookingDate, valueDate, code,
                    information));
            return this;
        }

        public Camt054 build() {
            return new Camt054(messageId, createdAt, notificationId, accountIdentification,
                    currency, entries);
        }
    }

    /**
     * Whether this message can tell the customer what the account holds.
     *
     * <p>It cannot. The method exists so a caller that wants a balance is directed to camt.053
     * rather than left to accumulate notifications into a figure that drifts.
     */
    public boolean carriesBalances() {
        return false;
    }

    public Money totalCredits() {
        Money total = Money.zero(currency);
        for (Camt053.Entry entry : entries) {
            if (entry.credit()) {
                total = total.plus(entry.amount());
            }
        }
        return total;
    }

    public Money totalDebits() {
        Money total = Money.zero(currency);
        for (Camt053.Entry entry : entries) {
            if (!entry.credit()) {
                total = total.plus(entry.amount());
            }
        }
        return total;
    }

    /** Only the incoming movements, which is what most notifications are subscribed for. */
    public List<Camt053.Entry> credits() {
        return entries.stream().filter(Camt053.Entry::credit).toList();
    }

    public XmlElement toXml() {
        List<XmlElement> notification = new ArrayList<>();
        notification.add(XmlElement.of("Id", notificationId));
        notification.add(XmlElement.of("CreDtTm", createdAt.toString()));
        notification.add(XmlElement.parent("Acct",
                XmlElement.parent("Id", XmlElement.of("IBAN", accountIdentification)),
                XmlElement.of("Ccy", currency.code())));

        for (Camt053.Entry entry : entries) {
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
            notification.add(XmlElement.parent("Ntry", element));
        }

        XmlElement body = XmlElement.parent("BkToCstmrDbtCdtNtfctn",
                XmlElement.parent("GrpHdr",
                        XmlElement.of("MsgId", messageId),
                        XmlElement.of("CreDtTm", createdAt.toString())),
                XmlElement.parent("Ntfctn", notification));

        return new XmlElement("Document", java.util.Map.of("xmlns", NAMESPACE), null,
                List.of(body));
    }

    public String render() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml().render();
    }

    public static Camt054 parse(String xml) {
        XmlElement document = XmlParser.parse(xml, NAMESPACE);
        XmlElement body = document.child("BkToCstmrDbtCdtNtfctn").orElseThrow(
                () -> new IllegalArgumentException(
                        "not a camt.054: no BkToCstmrDbtCdtNtfctn element"));
        XmlElement header = body.child("GrpHdr").orElseThrow(
                () -> new IllegalArgumentException("a camt.054 needs a group header"));
        XmlElement notification = body.child("Ntfctn").orElseThrow(
                () -> new IllegalArgumentException("a camt.054 needs a notification"));

        CurrencyUnit currency = Currencies.of(notification.requireTextAt("Acct", "Ccy"));
        List<Camt053.Entry> entries = new ArrayList<>();

        for (XmlElement element : notification.childrenNamed("Ntry")) {
            XmlElement amount = element.child("Amt").orElseThrow(
                    () -> new IllegalArgumentException("an entry with no amount"));
            String entryCurrency = amount.attribute("Ccy").orElseThrow(
                    () -> new IllegalArgumentException(
                            "an entry amount carries no Ccy attribute; an amount without its "
                                    + "currency is a number, not money"));

            entries.add(new Camt053.Entry(
                    element.textAt("NtryRef").orElse(null),
                    Money.of(new BigDecimal(amount.text()), Currencies.of(entryCurrency)),
                    "CRDT".equals(element.requireTextAt("CdtDbtInd")),
                    LocalDate.parse(element.requireTextAt("BookgDt", "Dt")),
                    LocalDate.parse(element.requireTextAt("ValDt", "Dt")),
                    element.textAt("BkTxCd", "Prtry", "Cd").orElse(null),
                    element.textAt("AddtlNtryInf").orElse(null)));
        }

        return new Camt054(
                header.requireTextAt("MsgId"),
                Instant.parse(header.requireTextAt("CreDtTm")),
                notification.requireTextAt("Id"),
                notification.requireTextAt("Acct", "Id", "IBAN"),
                currency,
                entries);
    }

    @Override
    public String toString() {
        return "camt.054 " + accountIdentification + ": " + entries.size()
                + " entries, no balances";
    }
}
