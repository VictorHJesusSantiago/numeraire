package com.numeraire.iso20022;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.iso20022.xml.XmlElement;
import com.numeraire.iso20022.xml.XmlParser;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * pacs.004: a payment return. Money that arrived and is going back.
 *
 * <p>A return is not a reversal and the distinction is the whole point of having a separate message
 * for it. A rejection (pacs.002 with RJCT) means the payment never settled and no money moved. A
 * return means it did settle, the funds reached the creditor's agent, and they are now being sent
 * back as a new payment in the opposite direction. The original stays settled; the return is its
 * own transaction with its own identifier and its own settlement date.
 *
 * <p>Getting that wrong in a ledger is expensive. Treating a return as a cancellation of the
 * original leaves both sides of the first payment reversed and the returned funds unaccounted for,
 * so the books are out by twice the amount.
 *
 * <p><b>The returned amount can be less than the original.</b> Charges taken along the way are not
 * given back, so a payment of a thousand can return as nine hundred and eighty. Code that asserts
 * the two are equal rejects a perfectly ordinary return, and code that assumes they are equal
 * posts the wrong figure.
 */
public record Pacs004(
        String messageId,
        Instant createdAt,
        String returnId,
        String originalEndToEndId,
        String originalMessageId,
        Money originalAmount,
        Money returnedAmount,
        LocalDate settlementDate,
        String reasonCode,
        String additionalInformation) {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:pacs.004.001.09";

    public Pacs004 {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(returnId, "returnId");
        Objects.requireNonNull(originalEndToEndId, "originalEndToEndId");
        Objects.requireNonNull(returnedAmount, "returnedAmount");
        Objects.requireNonNull(settlementDate, "settlementDate");

        if (!returnedAmount.isPositive()) {
            throw new IllegalArgumentException("a return moves a positive amount: " + returnedAmount);
        }
        if (originalAmount != null) {
            if (!originalAmount.hasSameCurrencyAs(returnedAmount)) {
                throw new IllegalArgumentException(
                        "the return is in " + returnedAmount.currency().code()
                                + " and the original was in " + originalAmount.currency().code());
            }
            if (returnedAmount.isGreaterThan(originalAmount)) {
                // More than was sent is never a return. It is a mistake or an attack, and either
                // way the receiving ledger must not post it.
                throw new IllegalArgumentException(
                        "the return of " + returnedAmount + " exceeds the original "
                                + originalAmount + "; a return cannot send back more than arrived");
            }
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String messageId = "RTN-" + System.nanoTime();
        private Instant createdAt = Instant.now();
        private String returnId;
        private String originalEndToEndId;
        private String originalMessageId;
        private Money originalAmount;
        private Money returnedAmount;
        private LocalDate settlementDate;
        private String reasonCode;
        private String additionalInformation;

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        /** The return's own identifier. It is a new payment and needs one. */
        public Builder returnId(String returnId) {
            this.returnId = returnId;
            return this;
        }

        public Builder returning(Pacs008 original) {
            this.originalEndToEndId = original.endToEndId();
            this.originalMessageId = original.messageId();
            this.originalAmount = original.interbankSettlementAmount();
            this.returnedAmount = original.interbankSettlementAmount();
            return this;
        }

        public Builder original(String endToEndId, String messageId, Money amount) {
            this.originalEndToEndId = endToEndId;
            this.originalMessageId = messageId;
            this.originalAmount = amount;
            if (this.returnedAmount == null) {
                this.returnedAmount = amount;
            }
            return this;
        }

        /** The amount actually returned, when charges were deducted along the way. */
        public Builder returnedAmount(Money amount) {
            this.returnedAmount = amount;
            return this;
        }

        public Builder settlementDate(LocalDate settlementDate) {
            this.settlementDate = settlementDate;
            return this;
        }

        public Builder because(ReasonCode reason, String information) {
            this.reasonCode = reason.code();
            this.additionalInformation = information;
            return this;
        }

        public Pacs004 build() {
            return new Pacs004(messageId, createdAt, returnId, originalEndToEndId,
                    originalMessageId, originalAmount, returnedAmount, settlementDate,
                    reasonCode, additionalInformation);
        }
    }

    /** What was kept along the way: the original less what came back. */
    public Money chargesDeducted() {
        if (originalAmount == null) {
            return Money.zero(returnedAmount.currency());
        }
        return originalAmount.minus(returnedAmount);
    }

    /** Whether the full amount came back. */
    public boolean isFullReturn() {
        return originalAmount == null || returnedAmount.equals(originalAmount);
    }

    public Optional<ReasonCode> reason() {
        return reasonCode == null ? Optional.empty() : ReasonCode.find(reasonCode);
    }

    // ------------------------------------------------------------------ the wire

    public XmlElement toXml() {
        List<XmlElement> transaction = new java.util.ArrayList<>();
        transaction.add(XmlElement.of("RtrId", returnId));
        transaction.add(XmlElement.parent("OrgnlGrpInf",
                originalMessageId == null ? null : XmlElement.of("OrgnlMsgId", originalMessageId),
                XmlElement.of("OrgnlMsgNmId", "pacs.008.001.08")));
        transaction.add(XmlElement.of("OrgnlEndToEndId", originalEndToEndId));
        if (originalAmount != null) {
            transaction.add(XmlElement.of("OrgnlIntrBkSttlmAmt",
                    originalAmount.toDecimal().toPlainString(),
                    "Ccy", originalAmount.currency().code()));
        }
        transaction.add(XmlElement.of("RtrdIntrBkSttlmAmt",
                returnedAmount.toDecimal().toPlainString(),
                "Ccy", returnedAmount.currency().code()));
        transaction.add(XmlElement.of("IntrBkSttlmDt", settlementDate.toString()));
        if (reasonCode != null) {
            transaction.add(XmlElement.parent("RtrRsnInf",
                    XmlElement.parent("Rsn", XmlElement.of("Cd", reasonCode)),
                    additionalInformation == null
                            ? null
                            : XmlElement.of("AddtlInf", additionalInformation)));
        }

        XmlElement body = XmlElement.parent("PmtRtr",
                XmlElement.parent("GrpHdr",
                        XmlElement.of("MsgId", messageId),
                        XmlElement.of("CreDtTm", createdAt.toString()),
                        XmlElement.of("NbOfTxs", "1")),
                XmlElement.parent("TxInf", transaction));

        return new XmlElement("Document", java.util.Map.of("xmlns", NAMESPACE), null,
                List.of(body));
    }

    public String render() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml().render();
    }

    public static Pacs004 parse(String xml) {
        XmlElement document = XmlParser.parse(xml, NAMESPACE);
        XmlElement body = document.child("PmtRtr").orElseThrow(
                () -> new IllegalArgumentException("not a pacs.004: no PmtRtr element"));
        XmlElement header = body.child("GrpHdr").orElseThrow(
                () -> new IllegalArgumentException("a pacs.004 needs a group header"));
        XmlElement transaction = body.child("TxInf").orElseThrow(
                () -> new IllegalArgumentException("a pacs.004 needs a transaction"));

        XmlElement returned = transaction.child("RtrdIntrBkSttlmAmt").orElseThrow(
                () -> new IllegalArgumentException("the returned amount is missing"));
        String returnedCurrency = returned.attribute("Ccy").orElseThrow(
                () -> new IllegalArgumentException(
                        "the returned amount carries no Ccy attribute; an amount without its "
                                + "currency is a number, not money"));

        Money originalAmount = transaction.child("OrgnlIntrBkSttlmAmt")
                .map(element -> Money.of(new BigDecimal(element.text()),
                        Currencies.of(element.attribute("Ccy").orElseThrow())))
                .orElse(null);

        return new Pacs004(
                header.requireTextAt("MsgId"),
                Instant.parse(header.requireTextAt("CreDtTm")),
                transaction.requireTextAt("RtrId"),
                transaction.requireTextAt("OrgnlEndToEndId"),
                transaction.textAt("OrgnlGrpInf", "OrgnlMsgId").orElse(null),
                originalAmount,
                Money.of(new BigDecimal(returned.text()), Currencies.of(returnedCurrency)),
                LocalDate.parse(transaction.requireTextAt("IntrBkSttlmDt")),
                transaction.textAt("RtrRsnInf", "Rsn", "Cd").orElse(null),
                transaction.textAt("RtrRsnInf", "AddtlInf").orElse(null));
    }

    @Override
    public String toString() {
        return "pacs.004 " + returnId + " returning " + returnedAmount
                + " of " + (originalAmount == null ? "?" : originalAmount)
                + (reasonCode == null ? "" : " (" + reasonCode + ")");
    }
}
