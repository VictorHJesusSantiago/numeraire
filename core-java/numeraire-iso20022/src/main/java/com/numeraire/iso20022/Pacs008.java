package com.numeraire.iso20022;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.iso20022.xml.XmlElement;
import com.numeraire.iso20022.xml.XmlParser;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * pacs.008: a customer credit transfer between financial institutions. The ISO 20022 message that
 * is replacing the MT103.
 *
 * <p>The differences from the MT are not cosmetic and two of them bite immediately:
 *
 * <ul>
 *   <li><b>The decimal separator is a full stop</b>, the exact opposite of the MT format. A system
 *       handling both has two amount formats that differ in one character, and the wrong one
 *       produces an amount a hundred times out that still parses.
 *   <li><b>The currency is an attribute, not part of the value.</b>
 *       {@code <IntrBkSttlmAmt Ccy="USD">1234.56</IntrBkSttlmAmt>} -- an amount read without its
 *       attribute is a number with no currency, and the default a careless reader supplies is
 *       usually its own.
 * </ul>
 *
 * <p>The structural gain is real: the remittance information is 140 characters against the MT's
 * four lines of 35, the parties have named fields rather than free text, and a structured
 * remittance block can carry an invoice reference a machine can reconcile. That last point is the
 * whole business case for the migration.
 */
public record Pacs008(
        String messageId,
        Instant createdAt,
        String instructionId,
        String endToEndId,
        String transactionId,
        Money interbankSettlementAmount,
        LocalDate settlementDate,
        String debtorName,
        String debtorAccount,
        String debtorAgentBic,
        String creditorName,
        String creditorAccount,
        String creditorAgentBic,
        String remittanceInformation,
        ChargeBearer chargeBearer) {

    /** Who pays the correspondent charges. The same idea as the MT's field 71A, renamed. */
    public enum ChargeBearer {
        /** The debtor pays everything; the creditor receives the full amount. MT's OUR. */
        DEBT,
        /** The creditor pays; the charges come out of the payment. MT's BEN. */
        CRED,
        /** Shared. MT's SHA. */
        SHAR,
        /** Following the service level agreed between the parties. No MT equivalent. */
        SLEV;

        public static ChargeBearer of(String code) {
            return valueOf(code.trim().toUpperCase());
        }
    }

    public Pacs008 {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(endToEndId, "endToEndId");
        Objects.requireNonNull(interbankSettlementAmount, "interbankSettlementAmount");
        Objects.requireNonNull(settlementDate, "settlementDate");
        Objects.requireNonNull(creditorName, "creditorName");
        Objects.requireNonNull(chargeBearer, "chargeBearer");

        if (remittanceInformation != null && remittanceInformation.length() > 140) {
            throw new IllegalArgumentException("unstructured remittance information holds 140 "
                    + "characters and this is " + remittanceInformation.length());
        }
        if (!interbankSettlementAmount.isPositive()) {
            throw new IllegalArgumentException(
                    "a settlement amount is positive: " + interbankSettlementAmount);
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String messageId;
        private Instant createdAt = Instant.now();
        private String instructionId;
        private String endToEndId;
        private String transactionId;
        private Money amount;
        private LocalDate settlementDate;
        private String debtorName;
        private String debtorAccount;
        private String debtorAgentBic;
        private String creditorName;
        private String creditorAccount;
        private String creditorAgentBic;
        private String remittanceInformation;
        private ChargeBearer chargeBearer = ChargeBearer.SLEV;

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder endToEndId(String endToEndId) {
            this.endToEndId = endToEndId;
            return this;
        }

        public Builder instructionId(String instructionId) {
            this.instructionId = instructionId;
            return this;
        }

        public Builder transactionId(String transactionId) {
            this.transactionId = transactionId;
            return this;
        }

        public Builder amount(Money amount) {
            this.amount = amount;
            return this;
        }

        public Builder settlementDate(LocalDate settlementDate) {
            this.settlementDate = settlementDate;
            return this;
        }

        public Builder debtor(String name, String account, String agentBic) {
            this.debtorName = name;
            this.debtorAccount = account;
            this.debtorAgentBic = agentBic;
            return this;
        }

        public Builder creditor(String name, String account, String agentBic) {
            this.creditorName = name;
            this.creditorAccount = account;
            this.creditorAgentBic = agentBic;
            return this;
        }

        public Builder remittanceInformation(String text) {
            this.remittanceInformation = text;
            return this;
        }

        public Builder chargeBearer(ChargeBearer chargeBearer) {
            this.chargeBearer = chargeBearer;
            return this;
        }

        public Pacs008 build() {
            return new Pacs008(messageId, createdAt, instructionId, endToEndId, transactionId,
                    amount, settlementDate, debtorName, debtorAccount, debtorAgentBic,
                    creditorName, creditorAccount, creditorAgentBic, remittanceInformation,
                    chargeBearer);
        }
    }

    // ------------------------------------------------------------------ rendering

    /** The namespace that identifies the message version. */
    public static final String NAMESPACE =
            "urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08";

    public XmlElement toXml() {
        List<XmlElement> groupHeader = new ArrayList<>();
        groupHeader.add(XmlElement.of("MsgId", messageId));
        groupHeader.add(XmlElement.of("CreDtTm", createdAt.toString()));
        groupHeader.add(XmlElement.of("NbOfTxs", "1"));
        groupHeader.add(XmlElement.parent("SttlmInf", XmlElement.of("SttlmMtd", "INDA")));

        List<XmlElement> transaction = new ArrayList<>();
        transaction.add(XmlElement.parent("PmtId",
                instructionId == null ? null : XmlElement.of("InstrId", instructionId),
                XmlElement.of("EndToEndId", endToEndId),
                transactionId == null ? null : XmlElement.of("TxId", transactionId)));

        // The currency is an attribute. An amount read without it is a number with no currency.
        transaction.add(XmlElement.of("IntrBkSttlmAmt",
                interbankSettlementAmount.toDecimal().toPlainString(),
                "Ccy", interbankSettlementAmount.currency().code()));
        transaction.add(XmlElement.of("IntrBkSttlmDt", settlementDate.toString()));
        transaction.add(XmlElement.of("ChrgBr", chargeBearer.name()));

        if (debtorName != null) {
            transaction.add(XmlElement.parent("Dbtr", XmlElement.of("Nm", debtorName)));
        }
        if (debtorAccount != null) {
            transaction.add(XmlElement.parent("DbtrAcct",
                    XmlElement.parent("Id", XmlElement.of("IBAN", debtorAccount))));
        }
        if (debtorAgentBic != null) {
            transaction.add(XmlElement.parent("DbtrAgt",
                    XmlElement.parent("FinInstnId", XmlElement.of("BICFI", debtorAgentBic))));
        }
        if (creditorAgentBic != null) {
            transaction.add(XmlElement.parent("CdtrAgt",
                    XmlElement.parent("FinInstnId", XmlElement.of("BICFI", creditorAgentBic))));
        }
        transaction.add(XmlElement.parent("Cdtr", XmlElement.of("Nm", creditorName)));
        if (creditorAccount != null) {
            transaction.add(XmlElement.parent("CdtrAcct",
                    XmlElement.parent("Id", XmlElement.of("IBAN", creditorAccount))));
        }
        if (remittanceInformation != null) {
            transaction.add(XmlElement.parent("RmtInf",
                    XmlElement.of("Ustrd", remittanceInformation)));
        }

        XmlElement body = XmlElement.parent("FIToFICstmrCdtTrf",
                XmlElement.parent("GrpHdr", groupHeader),
                XmlElement.parent("CdtTrfTxInf", transaction));

        return new XmlElement("Document", java.util.Map.of("xmlns", NAMESPACE), null,
                List.of(body));
    }

    public String render() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml().render();
    }

    // ------------------------------------------------------------------ parsing

    public static Pacs008 parse(String xml) {
        XmlElement document = XmlParser.parse(xml, NAMESPACE);
        XmlElement body = document.child("FIToFICstmrCdtTrf").orElseThrow(
                () -> new IllegalArgumentException(
                        "not a pacs.008: no FIToFICstmrCdtTrf element"));

        XmlElement header = body.child("GrpHdr").orElseThrow(
                () -> new IllegalArgumentException("a pacs.008 needs a group header"));
        XmlElement transaction = body.child("CdtTrfTxInf").orElseThrow(
                () -> new IllegalArgumentException("a pacs.008 needs a transaction"));

        XmlElement amount = transaction.child("IntrBkSttlmAmt").orElseThrow(
                () -> new IllegalArgumentException("the settlement amount is missing"));
        String currency = amount.attribute("Ccy").orElseThrow(
                () -> new IllegalArgumentException("the settlement amount carries no Ccy attribute;"
                        + " an amount without its currency is a number, not money"));

        return new Pacs008(
                header.requireTextAt("MsgId"),
                Instant.parse(header.requireTextAt("CreDtTm")),
                transaction.textAt("PmtId", "InstrId").orElse(null),
                transaction.requireTextAt("PmtId", "EndToEndId"),
                transaction.textAt("PmtId", "TxId").orElse(null),
                Money.of(new BigDecimal(amount.text()), Currencies.of(currency)),
                LocalDate.parse(transaction.requireTextAt("IntrBkSttlmDt")),
                transaction.textAt("Dbtr", "Nm").orElse(null),
                transaction.textAt("DbtrAcct", "Id", "IBAN").orElse(null),
                transaction.textAt("DbtrAgt", "FinInstnId", "BICFI").orElse(null),
                transaction.requireTextAt("Cdtr", "Nm"),
                transaction.textAt("CdtrAcct", "Id", "IBAN").orElse(null),
                transaction.textAt("CdtrAgt", "FinInstnId", "BICFI").orElse(null),
                transaction.textAt("RmtInf", "Ustrd").orElse(null),
                transaction.textAt("ChrgBr").map(ChargeBearer::of).orElse(ChargeBearer.SLEV));
    }

    public Optional<String> unstructuredRemittance() {
        return Optional.ofNullable(remittanceInformation);
    }

    /** Whether the creditor receives exactly the settlement amount. */
    public boolean creditorReceivesFullAmount() {
        return chargeBearer == ChargeBearer.DEBT;
    }

    @Override
    public String toString() {
        return "pacs.008 " + endToEndId + " " + interbankSettlementAmount
                + " settling " + settlementDate;
    }
}
