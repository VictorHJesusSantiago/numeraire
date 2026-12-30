package com.numeraire.iso20022;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.iso20022.xml.XmlElement;
import com.numeraire.iso20022.xml.XmlParser;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * camt.056: a request to cancel a payment. A <b>request</b>, and the word is the whole message.
 *
 * <p>This is the message most often implemented as though it were a command, and the mistake is
 * expensive in a way that only shows up later. Once a payment has settled, the money is in someone
 * else's account and it is legally theirs until they agree otherwise. The sending bank cannot take
 * it back; it can only ask. The receiving bank, in turn, usually cannot decide alone either — it
 * has to ask its customer, and the customer can say no.
 *
 * <p>So a camt.056 is the opening of a conversation that has three possible endings: the funds come
 * back, the beneficiary refuses, or nobody answers. A system that treats sending one as "the
 * payment is cancelled" will:
 *
 * <ul>
 *   <li>show the payer a reversed balance that never materialises;
 *   <li>release goods or credit against money that is still gone;
 *   <li>and reconcile to a figure the correspondent does not have.
 * </ul>
 *
 * <p>The answer arrives as a {@link Camt029}, and until it does the cancellation is <b>open</b>,
 * not done. That is why this message carries no outcome field at all: there is nothing here that
 * can express success, because success is not this message's to declare.
 *
 * <p><b>The reason code is not decoration.</b> It decides how hard the receiving bank will push its
 * customer, and in several jurisdictions whether it may debit the account without consent at all.
 * A duplicate or a technical error is the bank's own mistake and is usually recovered without
 * asking anyone; fraud opens a route that can freeze funds; a customer simply changing their mind
 * gets no special powers whatsoever and is the case most likely to end in a refusal.
 */
public record Camt056(
        String messageId,
        Instant createdAt,
        String caseId,
        String originalMessageId,
        String originalMessageName,
        String originalEndToEndId,
        Money originalAmount,
        CancellationReason reason,
        String additionalInformation) {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:camt.056.001.08";

    /**
     * Why the cancellation is being asked for.
     *
     * <p>{@link #recoverableWithoutConsent()} is the field that matters operationally: it separates
     * the bank's own errors, which it may generally correct, from a change of mind, which it may
     * not act on without the beneficiary agreeing.
     */
    public enum CancellationReason {
        /** DUPL — the payment was sent twice. The bank's own error. */
        DUPLICATE("DUPL", "Pagamento duplicado", true),
        /** TECH — a technical problem produced the payment. Also the bank's own error. */
        TECHNICAL("TECH", "Erro técnico", true),
        /** FRAD — the payment is fraudulent. Opens a route that can freeze the funds. */
        FRAUD("FRAD", "Pagamento fraudulento", false),
        /** CUST — the customer asked. No special powers at all; the beneficiary may simply say no. */
        CUSTOMER("CUST", "Solicitação do cliente", false),
        /** AGNT — an incorrect agent was used. */
        WRONG_AGENT("AGNT", "Instituição incorreta", true),
        /** CURR — the wrong currency was used. */
        WRONG_CURRENCY("CURR", "Moeda incorreta", true),
        /** UPAY — the payment was undue: it should not have been made at all. */
        UNDUE("UPAY", "Pagamento indevido", false),
        /** CUTA — cancelled because of an investigation into the amount. */
        AMOUNT_INVESTIGATION("CUTA", "Investigação de valor", false);

        private final String code;
        private final String description;
        private final boolean recoverableWithoutConsent;

        CancellationReason(String code, String description, boolean recoverableWithoutConsent) {
            this.code = code;
            this.description = description;
            this.recoverableWithoutConsent = recoverableWithoutConsent;
        }

        public String code() {
            return code;
        }

        public String description() {
            return description;
        }

        /**
         * Whether the receiving bank may generally debit the beneficiary without asking them.
         *
         * <p>True for the sending bank's own errors — a duplicate is money the beneficiary was
         * never owed. False for a change of mind, and false for fraud, which needs a different and
         * slower process rather than a faster one.
         */
        public boolean recoverableWithoutConsent() {
            return recoverableWithoutConsent;
        }

        public static Optional<CancellationReason> of(String code) {
            for (CancellationReason reason : values()) {
                if (reason.code.equals(code)) {
                    return Optional.of(reason);
                }
            }
            return Optional.empty();
        }
    }

    public Camt056 {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(caseId, "caseId");
        Objects.requireNonNull(originalEndToEndId, "originalEndToEndId");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(createdAt, "createdAt");

        if (caseId.isBlank()) {
            // The case identifier is what ties the request to its answer. Without it a camt.029
            // arriving later cannot be matched to anything, and the investigation is orphaned.
            throw new IllegalArgumentException(
                    "a cancellation needs a case identifier; it is what the camt.029 answers");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String messageId = "CANC-" + System.nanoTime();
        private Instant createdAt = Instant.now();
        private String caseId;
        private String originalMessageId;
        private String originalMessageName = "pacs.008.001.08";
        private String originalEndToEndId;
        private Money originalAmount;
        private CancellationReason reason;
        private String additionalInformation;

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        /** The case this opens. The camt.029 will quote it back. */
        public Builder caseId(String caseId) {
            this.caseId = caseId;
            return this;
        }

        /** Takes the identifiers from the payment being cancelled. */
        public Builder cancelling(Pacs008 original) {
            this.originalMessageId = original.messageId();
            this.originalEndToEndId = original.endToEndId();
            this.originalAmount = original.interbankSettlementAmount();
            return this;
        }

        public Builder original(String messageId, String endToEndId, Money amount) {
            this.originalMessageId = messageId;
            this.originalEndToEndId = endToEndId;
            this.originalAmount = amount;
            return this;
        }

        public Builder originalMessageName(String name) {
            this.originalMessageName = name;
            return this;
        }

        public Builder because(CancellationReason reason, String information) {
            this.reason = reason;
            this.additionalInformation = information;
            return this;
        }

        public Camt056 build() {
            return new Camt056(messageId, createdAt, caseId, originalMessageId, originalMessageName,
                    originalEndToEndId, originalAmount, reason, additionalInformation);
        }
    }

    /**
     * Whether the beneficiary has to agree before the money can move back.
     *
     * <p>The inverse of the reason's own flag, stated here because it is the question the operator
     * actually asks, and asking it the other way round is how a "cancelled" payment turns out not
     * to be.
     */
    public boolean needsBeneficiaryConsent() {
        return !reason.recoverableWithoutConsent();
    }

    /**
     * Builds the acceptance that would answer this request.
     *
     * <p>Convenience for the receiving side, and it exists to make the case identifier impossible
     * to get wrong: an answer that does not quote the right case is an answer to nothing.
     */
    public Camt029 accept(String messageId, Instant at) {
        return Camt029.builder()
                .messageId(messageId)
                .createdAt(at)
                .answering(this)
                .status(Camt029.CancellationStatus.CANCELLED)
                .build();
    }

    /** Builds the refusal that would answer this request. */
    public Camt029 refuse(String messageId, Instant at, Camt029.RejectionReason why) {
        return Camt029.builder()
                .messageId(messageId)
                .createdAt(at)
                .answering(this)
                .status(Camt029.CancellationStatus.REJECTED)
                .rejectedBecause(why)
                .build();
    }

    // ------------------------------------------------------------------ the wire

    public XmlElement toXml() {
        List<XmlElement> underlying = new ArrayList<>();
        underlying.add(XmlElement.parent("OrgnlGrpInf",
                originalMessageId == null ? null : XmlElement.of("OrgnlMsgId", originalMessageId),
                XmlElement.of("OrgnlMsgNmId", originalMessageName)));
        underlying.add(XmlElement.of("OrgnlEndToEndId", originalEndToEndId));
        if (originalAmount != null) {
            underlying.add(XmlElement.of("OrgnlIntrBkSttlmAmt",
                    originalAmount.toDecimal().toPlainString(),
                    "Ccy", originalAmount.currency().code()));
        }
        underlying.add(XmlElement.parent("CxlRsnInf",
                XmlElement.parent("Rsn", XmlElement.of("Cd", reason.code())),
                additionalInformation == null
                        ? null
                        : XmlElement.of("AddtlInf", additionalInformation)));

        XmlElement body = XmlElement.parent("FIToFIPmtCxlReq",
                XmlElement.parent("Assgnmt",
                        XmlElement.of("Id", messageId),
                        XmlElement.of("CreDtTm", createdAt.toString())),
                XmlElement.parent("Case", XmlElement.of("Id", caseId)),
                XmlElement.parent("Undrlyg",
                        XmlElement.parent("TxInf", underlying)));

        return new XmlElement("Document", Map.of("xmlns", NAMESPACE), null, List.of(body));
    }

    public String render() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml().render();
    }

    public static Camt056 parse(String xml) {
        XmlElement document = XmlParser.parse(xml, NAMESPACE);
        XmlElement body = document.child("FIToFIPmtCxlReq").orElseThrow(
                () -> new IllegalArgumentException("not a camt.056: no FIToFIPmtCxlReq element"));
        XmlElement assignment = body.child("Assgnmt").orElseThrow(
                () -> new IllegalArgumentException("a camt.056 needs an assignment"));
        XmlElement transaction = body.path("Undrlyg", "TxInf").orElseThrow(
                () -> new IllegalArgumentException("a camt.056 needs an underlying transaction"));

        String reasonCode = transaction.textAt("CxlRsnInf", "Rsn", "Cd").orElseThrow(
                () -> new IllegalArgumentException(
                        "a cancellation states its reason; it decides what the receiver may do"));

        Money amount = transaction.child("OrgnlIntrBkSttlmAmt")
                .map(element -> Money.of(new BigDecimal(element.text()),
                        Currencies.of(element.attribute("Ccy").orElseThrow())))
                .orElse(null);

        return new Camt056(
                assignment.requireTextAt("Id"),
                Instant.parse(assignment.requireTextAt("CreDtTm")),
                body.requireTextAt("Case", "Id"),
                transaction.textAt("OrgnlGrpInf", "OrgnlMsgId").orElse(null),
                transaction.textAt("OrgnlGrpInf", "OrgnlMsgNmId").orElse("pacs.008.001.08"),
                transaction.requireTextAt("OrgnlEndToEndId"),
                amount,
                CancellationReason.of(reasonCode).orElseThrow(
                        () -> new IllegalArgumentException("unknown cancellation reason " + reasonCode)),
                transaction.textAt("CxlRsnInf", "AddtlInf").orElse(null));
    }

    @Override
    public String toString() {
        return "camt.056 case " + caseId + " asking to cancel " + originalEndToEndId
                + " (" + reason.code() + ")";
    }
}
