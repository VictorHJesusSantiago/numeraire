package com.numeraire.iso20022;

import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import com.numeraire.iso20022.xml.XmlElement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * camt.052: an intraday account report. Everything in it is <b>provisional</b>.
 *
 * <p>It is the sibling of {@link Camt053} and the difference is not the shape of the message, it is
 * the standing of what it says. A camt.053 is the end-of-day statement: the balances are struck,
 * the entries are booked, and the bank will not change them. A camt.052 is a snapshot of a day
 * still in progress, and it carries entries that are merely <i>pending</i> — an incoming payment
 * the bank has seen but not yet booked, a card authorisation that has not cleared, a cheque not yet
 * settled.
 *
 * <p><b>Pending entries can vanish.</b> Not be reversed — vanish, with no trace and no
 * corresponding reversal entry, because they were never booked in the first place. A reconciliation
 * that treats a camt.052 as authoritative will match an invoice against a payment that later fails
 * to arrive, and there will be nothing in any subsequent file explaining where it went. The
 * evidence simply is not produced.
 *
 * <p>So this class does two things a camt.053 does not need to. It keeps booked and pending entries
 * apart and refuses to add them together into one figure; and it exposes the balance twice, as the
 * money that is actually there and as the money that may be there by the end of the day. Anything
 * that has to be right — a payment run, a sweep, a credit decision — uses the first.
 */
public record Camt052(
        String messageId,
        Instant createdAt,
        String reportId,
        String account,
        CurrencyUnit currency,
        Instant asOf,
        LocalDate businessDate,
        Money openingBooked,
        List<Entry> entries) {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:camt.052.001.08";

    /** One movement, booked or not. */
    public record Entry(
            String reference,
            Money amount,
            boolean credit,
            Status status,
            LocalDate valueDate,
            String bankTransactionCode,
            String additionalInformation) {

        /** Whether the bank has actually booked it. */
        public enum Status {
            /** BOOK — booked. It is in the account and it will appear on the statement. */
            BOOKED("BOOK"),
            /** PDNG — pending. It may never happen, and if it does not there will be no notice. */
            PENDING("PDNG"),
            /** INFO — informational only. It moves nothing at all. */
            INFORMATION("INFO");

            private final String code;

            Status(String code) {
                this.code = code;
            }

            public String code() {
                return code;
            }

            /** Whether this entry may be relied upon. */
            public boolean isCertain() {
                return this == BOOKED;
            }
        }

        public Entry {
            Objects.requireNonNull(reference, "reference");
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(status, "status");

            if (!amount.isPositive()) {
                // Direction is carried by the credit flag, not by the sign. A negative amount with
                // a credit flag is two statements of direction that can disagree.
                throw new IllegalArgumentException(
                        "an entry's amount is positive and its direction is the credit flag; "
                                + amount + " is signed");
            }
        }

        /** The amount as it affects the balance: positive for a credit, negative for a debit. */
        public Money signedAmount() {
            return credit ? amount : amount.negated();
        }
    }

    public Camt052 {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(reportId, "reportId");
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(openingBooked, "openingBooked");
        entries = List.copyOf(Objects.requireNonNull(entries, "entries"));

        if (!openingBooked.currency().equals(currency)) {
            throw new IllegalArgumentException(
                    "the report is in " + currency.code() + " and the opening balance is in "
                            + openingBooked.currency().code());
        }
        for (Entry entry : entries) {
            if (!entry.amount().currency().equals(currency)) {
                throw new IllegalArgumentException(
                        "entry " + entry.reference() + " is in " + entry.amount().currency().code()
                                + " and the report is in " + currency.code());
            }
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String messageId = "CAMT052-" + System.nanoTime();
        private Instant createdAt = Instant.now();
        private String reportId = "RPT-1";
        private String account;
        private CurrencyUnit currency;
        private Instant asOf;
        private LocalDate businessDate;
        private Money openingBooked;
        private final List<Entry> entries = new ArrayList<>();

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder reportId(String reportId) {
            this.reportId = reportId;
            return this;
        }

        public Builder account(String account, CurrencyUnit currency) {
            this.account = account;
            this.currency = currency;
            return this;
        }

        /** The moment the snapshot was taken. An intraday report without one is undatable. */
        public Builder asOf(Instant asOf, LocalDate businessDate) {
            this.asOf = asOf;
            this.businessDate = businessDate;
            return this;
        }

        /** The opening balance, which is booked by definition: it came from yesterday's statement. */
        public Builder opening(Money balance) {
            this.openingBooked = balance;
            return this;
        }

        public Builder booked(String reference, Money amount, boolean credit, LocalDate valueDate,
                String code) {
            entries.add(new Entry(reference, amount, credit, Entry.Status.BOOKED, valueDate, code,
                    null));
            return this;
        }

        /** An entry the bank has seen and not booked. It may never happen. */
        public Builder pending(String reference, Money amount, boolean credit, LocalDate valueDate,
                String code) {
            entries.add(new Entry(reference, amount, credit, Entry.Status.PENDING, valueDate, code,
                    null));
            return this;
        }

        public Builder entry(Entry entry) {
            entries.add(entry);
            return this;
        }

        public Camt052 build() {
            return new Camt052(messageId, createdAt, reportId, account, currency, asOf,
                    businessDate, openingBooked, entries);
        }
    }

    /** The entries the bank has actually booked. */
    public List<Entry> bookedEntries() {
        return entries.stream().filter(entry -> entry.status() == Entry.Status.BOOKED).toList();
    }

    /** The entries that may still evaporate without trace. */
    public List<Entry> pendingEntries() {
        return entries.stream().filter(entry -> entry.status() == Entry.Status.PENDING).toList();
    }

    /**
     * The money that is actually in the account.
     *
     * <p>Opening plus booked entries only. This is the figure anything consequential uses.
     */
    public Money bookedBalance() {
        Money balance = openingBooked;
        for (Entry entry : bookedEntries()) {
            balance = balance.plus(entry.signedAmount());
        }
        return balance;
    }

    /**
     * What the balance would be if every pending entry completed.
     *
     * <p>Named "expected" rather than "available" on purpose. It is a forecast, and the pending
     * half of it has no guarantee behind it at all.
     */
    public Money expectedBalance() {
        Money balance = bookedBalance();
        for (Entry entry : pendingEntries()) {
            balance = balance.plus(entry.signedAmount());
        }
        return balance;
    }

    /** How much of the expected balance is not yet certain. */
    public Money pendingAmount() {
        return expectedBalance().minus(bookedBalance());
    }

    /**
     * Whether this report can be used as a final record.
     *
     * <p>Always false. It is a method rather than a comment because the question gets asked in code,
     * and answering it there is more use than answering it in a document nobody opens.
     */
    public boolean isFinal() {
        return false;
    }

    /**
     * Whether anything here could still change.
     *
     * <p>A report with no pending entries is still not final — more entries can arrive before the
     * day closes — but it is one whose current contents are all booked, which is a weaker and
     * genuinely useful thing to know.
     */
    public boolean allEntriesAreBooked() {
        return pendingEntries().isEmpty();
    }

    // ------------------------------------------------------------------ the wire

    public XmlElement toXml() {
        List<XmlElement> report = new ArrayList<>();
        report.add(XmlElement.of("Id", reportId));
        report.add(XmlElement.of("CreDtTm", (asOf == null ? createdAt : asOf).toString()));
        report.add(XmlElement.parent("Acct",
                XmlElement.parent("Id", XmlElement.of("IBAN", account)),
                XmlElement.of("Ccy", currency.code())));

        report.add(balanceElement("OPBD", openingBooked));
        report.add(balanceElement("ITBD", bookedBalance()));

        for (Entry entry : entries) {
            List<XmlElement> parts = new ArrayList<>();
            parts.add(XmlElement.of("NtryRef", entry.reference()));
            parts.add(XmlElement.of("Amt", entry.amount().toDecimal().toPlainString(),
                    "Ccy", entry.amount().currency().code()));
            parts.add(XmlElement.of("CdtDbtInd", entry.credit() ? "CRDT" : "DBIT"));
            parts.add(XmlElement.of("Sts", entry.status().code()));
            if (entry.valueDate() != null) {
                parts.add(XmlElement.parent("ValDt", XmlElement.of("Dt", entry.valueDate().toString())));
            }
            if (entry.bankTransactionCode() != null) {
                parts.add(XmlElement.parent("BkTxCd",
                        XmlElement.parent("Prtry", XmlElement.of("Cd", entry.bankTransactionCode()))));
            }
            if (entry.additionalInformation() != null) {
                parts.add(XmlElement.of("AddtlNtryInf", entry.additionalInformation()));
            }
            report.add(XmlElement.parent("Ntry", parts));
        }

        XmlElement body = XmlElement.parent("BkToCstmrAcctRpt",
                XmlElement.parent("GrpHdr",
                        XmlElement.of("MsgId", messageId),
                        XmlElement.of("CreDtTm", createdAt.toString())),
                XmlElement.parent("Rpt", report));

        return new XmlElement("Document", Map.of("xmlns", NAMESPACE), null, List.of(body));
    }

    private XmlElement balanceElement(String code, Money amount) {
        return XmlElement.parent("Bal",
                XmlElement.parent("Tp",
                        XmlElement.parent("CdOrPrtry", XmlElement.of("Cd", code))),
                XmlElement.of("Amt", amount.abs().toDecimal().toPlainString(),
                        "Ccy", amount.currency().code()),
                XmlElement.of("CdtDbtInd", amount.isNegative() ? "DBIT" : "CRDT"),
                XmlElement.parent("Dt",
                        XmlElement.of("Dt", (businessDate == null
                                ? LocalDate.ofInstant(createdAt, java.time.ZoneOffset.UTC)
                                : businessDate).toString())));
    }

    public String render() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml().render();
    }

    @Override
    public String toString() {
        return "camt.052 " + reportId + " for " + account + ": booked " + bookedBalance()
                + ", expected " + expectedBalance();
    }
}
