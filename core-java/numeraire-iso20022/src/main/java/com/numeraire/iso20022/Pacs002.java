package com.numeraire.iso20022;

import com.numeraire.iso20022.xml.XmlElement;
import com.numeraire.iso20022.xml.XmlParser;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * pacs.002: the status report that answers a pacs.008.
 *
 * <p>Every payment instruction gets one, and it is the only thing that tells the sender what
 * happened. A system that sends payments and does not process status reports believes every
 * payment it ever sent succeeded, which is true often enough to go unnoticed for months.
 *
 * <p>The status is a four-letter code and the distinction between two of them is the one that
 * matters operationally:
 *
 * <ul>
 *   <li>{@code ACTC} -- accepted for technical validation. The message was well formed. It says
 *       nothing at all about whether money moved.
 *   <li>{@code ACSC} -- accepted, settlement completed. The money moved.
 * </ul>
 *
 * <p><b>Treating ACTC as success is the classic error.</b> It means the receiving system could read
 * the file, and a payment that is well formed and then rejected for insufficient funds is ACTC
 * followed later by RJCT. A sender that stops at the first report marks it paid and never learns
 * otherwise.
 *
 * <p>One report can cover many payments, and each carries its own status: a file of a thousand can
 * come back with nine hundred and ninety accepted and ten rejected, in one message. Reading the
 * group status and applying it to all of them loses the ten.
 */
public record Pacs002(
        String messageId,
        Instant createdAt,
        String originalMessageId,
        String originalMessageName,
        List<TransactionStatus> statuses) {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:pacs.002.001.10";

    /** The status of one payment within the report. */
    public record TransactionStatus(
            String originalEndToEndId,
            String status,
            String reasonCode,
            String additionalInformation) {

        public TransactionStatus {
            Objects.requireNonNull(originalEndToEndId, "originalEndToEndId");
            Objects.requireNonNull(status, "status");
        }

        /** Settlement completed. The only status that means the money moved. */
        public boolean isSettled() {
            return "ACSC".equals(status);
        }

        /**
         * Accepted for technical validation, and nothing more.
         *
         * <p>The message was well formed. A payment can be ACTC and then rejected minutes later.
         */
        public boolean isTechnicallyAccepted() {
            return "ACTC".equals(status) || "ACCP".equals(status);
        }

        public boolean isRejected() {
            return "RJCT".equals(status);
        }

        public boolean isPending() {
            return "PDNG".equals(status);
        }

        /** Whether this payment's outcome is decided. Pending and ACTC are not. */
        public boolean isFinal() {
            return isSettled() || isRejected();
        }

        public Optional<ReasonCode> reason() {
            return reasonCode == null ? Optional.empty() : ReasonCode.find(reasonCode);
        }

        /** What can be done about it: retry, escalate, or nothing. */
        public ReasonCode.Disposition disposition() {
            if (isSettled()) {
                return ReasonCode.Disposition.ACCEPTED;
            }
            if (reasonCode == null) {
                return ReasonCode.Disposition.UNKNOWN;
            }
            return ReasonCode.dispositionOf(reasonCode);
        }

        @Override
        public String toString() {
            return originalEndToEndId + " " + status
                    + (reasonCode == null ? "" : " (" + reasonCode + ")");
        }
    }

    public Pacs002 {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(createdAt, "createdAt");
        statuses = List.copyOf(statuses);
        if (statuses.isEmpty()) {
            throw new IllegalArgumentException("a status report with no statuses reports nothing");
        }
    }

    // ------------------------------------------------------------------ building

    public static Builder replyingTo(Pacs008 original) {
        return new Builder()
                .originalMessage(original.messageId(), "pacs.008.001.08");
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String messageId = "STATUS-" + System.nanoTime();
        private Instant createdAt = Instant.now();
        private String originalMessageId;
        private String originalMessageName = "pacs.008.001.08";
        private final List<TransactionStatus> statuses = new ArrayList<>();

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder originalMessage(String id, String name) {
            this.originalMessageId = id;
            this.originalMessageName = name;
            return this;
        }

        /** Settlement completed: the money moved. */
        public Builder settled(String endToEndId) {
            statuses.add(new TransactionStatus(endToEndId, "ACSC", null, null));
            return this;
        }

        /** Technically accepted, which is not the same as paid. */
        public Builder technicallyAccepted(String endToEndId) {
            statuses.add(new TransactionStatus(endToEndId, "ACTC", null, null));
            return this;
        }

        public Builder rejected(String endToEndId, ReasonCode reason, String information) {
            statuses.add(new TransactionStatus(endToEndId, "RJCT", reason.code(), information));
            return this;
        }

        public Builder pending(String endToEndId, String information) {
            statuses.add(new TransactionStatus(endToEndId, "PDNG", null, information));
            return this;
        }

        public Pacs002 build() {
            return new Pacs002(messageId, createdAt, originalMessageId, originalMessageName,
                    statuses);
        }
    }

    // ------------------------------------------------------------------ reading

    public Optional<TransactionStatus> statusOf(String endToEndId) {
        for (TransactionStatus status : statuses) {
            if (status.originalEndToEndId().equals(endToEndId)) {
                return Optional.of(status);
            }
        }
        return Optional.empty();
    }

    public List<TransactionStatus> settled() {
        return statuses.stream().filter(TransactionStatus::isSettled).toList();
    }

    public List<TransactionStatus> rejected() {
        return statuses.stream().filter(TransactionStatus::isRejected).toList();
    }

    /** The payments whose outcome is still open. They must not be marked paid. */
    public List<TransactionStatus> undecided() {
        return statuses.stream().filter(status -> !status.isFinal()).toList();
    }

    /** Whether every payment in the report settled. */
    public boolean allSettled() {
        return statuses.stream().allMatch(TransactionStatus::isSettled);
    }

    // ------------------------------------------------------------------ the wire

    public XmlElement toXml() {
        List<XmlElement> header = new ArrayList<>();
        header.add(XmlElement.of("MsgId", messageId));
        header.add(XmlElement.of("CreDtTm", createdAt.toString()));

        List<XmlElement> reference = new ArrayList<>();
        if (originalMessageId != null) {
            reference.add(XmlElement.of("OrgnlMsgId", originalMessageId));
        }
        reference.add(XmlElement.of("OrgnlMsgNmId", originalMessageName));

        List<XmlElement> body = new ArrayList<>();
        body.add(XmlElement.parent("GrpHdr", header));
        body.add(XmlElement.parent("OrgnlGrpInfAndSts", reference));

        for (TransactionStatus status : statuses) {
            List<XmlElement> transaction = new ArrayList<>();
            transaction.add(XmlElement.of("OrgnlEndToEndId", status.originalEndToEndId()));
            transaction.add(XmlElement.of("TxSts", status.status()));
            if (status.reasonCode() != null) {
                List<XmlElement> reasonInfo = new ArrayList<>();
                reasonInfo.add(XmlElement.parent("Rsn", XmlElement.of("Cd", status.reasonCode())));
                if (status.additionalInformation() != null) {
                    reasonInfo.add(XmlElement.of("AddtlInf", status.additionalInformation()));
                }
                transaction.add(XmlElement.parent("StsRsnInf", reasonInfo));
            } else if (status.additionalInformation() != null) {
                transaction.add(XmlElement.parent("StsRsnInf",
                        XmlElement.of("AddtlInf", status.additionalInformation())));
            }
            body.add(XmlElement.parent("TxInfAndSts", transaction));
        }

        return new XmlElement("Document", java.util.Map.of("xmlns", NAMESPACE), null,
                List.of(XmlElement.parent("FIToFIPmtStsRpt", body)));
    }

    public String render() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml().render();
    }

    public static Pacs002 parse(String xml) {
        XmlElement document = XmlParser.parse(xml, NAMESPACE);
        XmlElement body = document.child("FIToFIPmtStsRpt").orElseThrow(
                () -> new IllegalArgumentException("not a pacs.002: no FIToFIPmtStsRpt element"));

        XmlElement header = body.child("GrpHdr").orElseThrow(
                () -> new IllegalArgumentException("a pacs.002 needs a group header"));

        List<TransactionStatus> statuses = new ArrayList<>();
        for (XmlElement transaction : body.childrenNamed("TxInfAndSts")) {
            statuses.add(new TransactionStatus(
                    transaction.requireTextAt("OrgnlEndToEndId"),
                    transaction.requireTextAt("TxSts"),
                    transaction.textAt("StsRsnInf", "Rsn", "Cd").orElse(null),
                    transaction.textAt("StsRsnInf", "AddtlInf").orElse(null)));
        }

        return new Pacs002(
                header.requireTextAt("MsgId"),
                Instant.parse(header.requireTextAt("CreDtTm")),
                body.textAt("OrgnlGrpInfAndSts", "OrgnlMsgId").orElse(null),
                body.textAt("OrgnlGrpInfAndSts", "OrgnlMsgNmId").orElse("pacs.008.001.08"),
                statuses);
    }

    @Override
    public String toString() {
        return "pacs.002 " + messageId + ": " + settled().size() + " settled, "
                + rejected().size() + " rejected, " + undecided().size() + " undecided";
    }
}
