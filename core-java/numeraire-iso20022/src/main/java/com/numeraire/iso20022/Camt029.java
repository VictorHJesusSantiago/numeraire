package com.numeraire.iso20022;

import com.numeraire.iso20022.xml.XmlElement;
import com.numeraire.iso20022.xml.XmlParser;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * camt.029: the answer to a {@link Camt056}. The message that closes an investigation, or does not.
 *
 * <p>Its formal name is "resolution of investigation", and the word resolution is doing less work
 * than it appears to. Three of the statuses it can carry do not resolve anything — they say the
 * investigation is still running, or that it has been passed to someone else. Only two are
 * endings, and one of those is a refusal.
 *
 * <p><b>The refusal is the case implementations forget.</b> A cancellation request that comes back
 * as {@code RJCR} means the money is staying where it is: the beneficiary said no, or had already
 * spent it, or the receiving bank's own rules do not permit the debit. That is a completely normal
 * outcome and it is not an error — but a system that only handles the accepted path will leave the
 * case open forever, and the payer will keep being told their refund is "in progress" for as long
 * as anyone is willing to keep asking.
 *
 * <p>The second thing worth stating: <b>an accepted cancellation is not money in the account.</b>
 * {@code CNCL} says the receiving bank agreed and will send the funds back; the funds themselves
 * arrive as a separate {@link Pacs004} return, with its own settlement date, possibly days later
 * and possibly for less after charges. Posting a credit when the camt.029 arrives books money that
 * has not moved.
 */
public record Camt029(
        String messageId,
        Instant createdAt,
        String caseId,
        String originalMessageId,
        String originalEndToEndId,
        CancellationStatus status,
        RejectionReason rejectionReason,
        String additionalInformation) {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:camt.029.001.09";

    /** How the investigation stands. */
    public enum CancellationStatus {
        /** CNCL — the cancellation was accepted. The funds will follow as a pacs.004. */
        CANCELLED("CNCL", "Cancelamento aceito", true),
        /** RJCR — the cancellation was refused. The money is staying where it is. */
        REJECTED("RJCR", "Cancelamento recusado", true),
        /** PDCR — pending. Nobody has decided yet. */
        PENDING("PDCR", "Cancelamento pendente", false),
        /** ACVA — accepted, awaiting the value date. */
        ACCEPTED_PENDING_VALUE("ACVA", "Aceito, aguardando data de valor", false),
        /** PECR — partially executed: some of the amount is coming back. */
        PARTIALLY_CANCELLED("PECR", "Cancelamento parcial", true);

        private final String code;
        private final String description;
        private final boolean terminal;

        CancellationStatus(String code, String description, boolean terminal) {
            this.code = code;
            this.description = description;
            this.terminal = terminal;
        }

        public String code() {
            return code;
        }

        public String description() {
            return description;
        }

        /**
         * Whether the investigation is over.
         *
         * <p>Three of the five statuses are not endings, and a case left open on one of them is a
         * customer being told "in progress" indefinitely.
         */
        public boolean isTerminal() {
            return terminal;
        }

        /** Whether a return should be expected as a consequence. */
        public boolean expectsReturn() {
            return this == CANCELLED || this == PARTIALLY_CANCELLED || this == ACCEPTED_PENDING_VALUE;
        }

        public static Optional<CancellationStatus> of(String code) {
            for (CancellationStatus status : values()) {
                if (status.code.equals(code)) {
                    return Optional.of(status);
                }
            }
            return Optional.empty();
        }
    }

    /** Why a cancellation was refused. Each one is a different conversation with the payer. */
    public enum RejectionReason {
        /** LEGL — a legal reason prevents the debit. */
        LEGAL("LEGL", "Impedimento legal"),
        /** AGNT — the beneficiary's agent refused. */
        AGENT_REFUSED("AGNT", "Instituição do recebedor recusou"),
        /** CUST — the beneficiary refused. The commonest, and entirely their right. */
        BENEFICIARY_REFUSED("CUST", "Recebedor recusou a devolução"),
        /** NOOR — no original transaction was received. There is nothing to cancel. */
        NO_ORIGINAL("NOOR", "Transação original não encontrada"),
        /** ARDT — already returned. The money is on its way by another route. */
        ALREADY_RETURNED("ARDT", "Valor já devolvido"),
        /** NOAS — no answer from the beneficiary. */
        NO_ANSWER("NOAS", "Sem resposta do recebedor"),
        /** INSU — insufficient funds. It was spent. */
        INSUFFICIENT_FUNDS("INSU", "Saldo insuficiente na conta do recebedor"),
        /** RQDA — the requested date has passed. */
        TOO_LATE("RQDA", "Fora do prazo");

        private final String code;
        private final String description;

        RejectionReason(String code, String description) {
            this.code = code;
            this.description = description;
        }

        public String code() {
            return code;
        }

        public String description() {
            return description;
        }

        public static Optional<RejectionReason> of(String code) {
            for (RejectionReason reason : values()) {
                if (reason.code.equals(code)) {
                    return Optional.of(reason);
                }
            }
            return Optional.empty();
        }
    }

    public Camt029 {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(caseId, "caseId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");

        if (status == CancellationStatus.REJECTED && rejectionReason == null) {
            // A refusal without a reason cannot be explained to the payer, and it is the payer who
            // has to decide what to do next.
            throw new IllegalArgumentException(
                    "a refused cancellation states why; the payer has to be told something more "
                            + "useful than that it did not work");
        }
        if (status != CancellationStatus.REJECTED && rejectionReason != null) {
            throw new IllegalArgumentException(
                    "a rejection reason on a " + status.code() + " answer contradicts itself");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String messageId = "RESO-" + System.nanoTime();
        private Instant createdAt = Instant.now();
        private String caseId;
        private String originalMessageId;
        private String originalEndToEndId;
        private CancellationStatus status;
        private RejectionReason rejectionReason;
        private String additionalInformation;

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        /** Takes the case and the identifiers from the request being answered. */
        public Builder answering(Camt056 request) {
            this.caseId = request.caseId();
            this.originalMessageId = request.originalMessageId();
            this.originalEndToEndId = request.originalEndToEndId();
            return this;
        }

        public Builder caseId(String caseId) {
            this.caseId = caseId;
            return this;
        }

        public Builder original(String messageId, String endToEndId) {
            this.originalMessageId = messageId;
            this.originalEndToEndId = endToEndId;
            return this;
        }

        public Builder status(CancellationStatus status) {
            this.status = status;
            return this;
        }

        public Builder rejectedBecause(RejectionReason reason) {
            this.status = CancellationStatus.REJECTED;
            this.rejectionReason = reason;
            return this;
        }

        public Builder additionalInformation(String information) {
            this.additionalInformation = information;
            return this;
        }

        public Camt029 build() {
            return new Camt029(messageId, createdAt, caseId, originalMessageId, originalEndToEndId,
                    status, rejectionReason, additionalInformation);
        }
    }

    /** Whether this answer closes the case. */
    public boolean closesTheCase() {
        return status.isTerminal();
    }

    /**
     * Whether a {@link Pacs004} should be expected to follow.
     *
     * <p>The distinction that keeps the ledger honest: this message agrees that money will come
     * back, and the money coming back is a different message with a different date.
     */
    public boolean expectsReturn() {
        return status.expectsReturn();
    }

    /**
     * Whether this answers a particular request.
     *
     * <p>Matched on the case identifier, which is the only thing tying the two together.
     */
    public boolean answers(Camt056 request) {
        return request != null && caseId.equals(request.caseId());
    }

    /** What to tell the payer. */
    public String payerMessage() {
        return switch (status) {
            case CANCELLED -> "O cancelamento foi aceito e o valor será devolvido";
            case PARTIALLY_CANCELLED -> "O cancelamento foi aceito parcialmente e parte do valor "
                    + "será devolvida";
            case ACCEPTED_PENDING_VALUE -> "O cancelamento foi aceito e aguarda a data de valor";
            case PENDING -> "O pedido de cancelamento está em análise";
            case REJECTED -> "O cancelamento foi recusado: " + rejectionReason.description();
        };
    }

    // ------------------------------------------------------------------ the wire

    public XmlElement toXml() {
        List<XmlElement> resolution = new ArrayList<>();
        resolution.add(XmlElement.of("CxlStsId", messageId));
        if (originalEndToEndId != null) {
            resolution.add(XmlElement.parent("OrgnlGrpInf",
                    originalMessageId == null
                            ? null
                            : XmlElement.of("OrgnlMsgId", originalMessageId),
                    XmlElement.of("OrgnlMsgNmId", "camt.056.001.08")));
            resolution.add(XmlElement.of("OrgnlEndToEndId", originalEndToEndId));
        }
        resolution.add(XmlElement.parent("CxlStsRsnInf",
                XmlElement.of("Cd", status.code()),
                rejectionReason == null
                        ? null
                        : XmlElement.parent("Rsn", XmlElement.of("Cd", rejectionReason.code())),
                additionalInformation == null
                        ? null
                        : XmlElement.of("AddtlInf", additionalInformation)));

        XmlElement body = XmlElement.parent("RsltnOfInvstgtn",
                XmlElement.parent("Assgnmt",
                        XmlElement.of("Id", messageId),
                        XmlElement.of("CreDtTm", createdAt.toString())),
                XmlElement.parent("Case", XmlElement.of("Id", caseId)),
                XmlElement.parent("Sts", XmlElement.of("Conf", status.code())),
                XmlElement.parent("CxlDtls",
                        XmlElement.parent("TxInfAndSts", resolution)));

        return new XmlElement("Document", Map.of("xmlns", NAMESPACE), null, List.of(body));
    }

    public String render() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml().render();
    }

    public static Camt029 parse(String xml) {
        XmlElement document = XmlParser.parse(xml, NAMESPACE);
        XmlElement body = document.child("RsltnOfInvstgtn").orElseThrow(
                () -> new IllegalArgumentException("not a camt.029: no RsltnOfInvstgtn element"));
        XmlElement assignment = body.child("Assgnmt").orElseThrow(
                () -> new IllegalArgumentException("a camt.029 needs an assignment"));

        String statusCode = body.requireTextAt("Sts", "Conf");
        CancellationStatus status = CancellationStatus.of(statusCode).orElseThrow(
                () -> new IllegalArgumentException("unknown cancellation status " + statusCode));

        Optional<XmlElement> details = body.path("CxlDtls", "TxInfAndSts");
        RejectionReason rejection = details
                .flatMap(element -> element.textAt("CxlStsRsnInf", "Rsn", "Cd"))
                .flatMap(RejectionReason::of)
                .orElse(null);

        return new Camt029(
                assignment.requireTextAt("Id"),
                Instant.parse(assignment.requireTextAt("CreDtTm")),
                body.requireTextAt("Case", "Id"),
                details.flatMap(element -> element.textAt("OrgnlGrpInf", "OrgnlMsgId")).orElse(null),
                details.flatMap(element -> element.textAt("OrgnlEndToEndId")).orElse(null),
                status,
                rejection,
                details.flatMap(element -> element.textAt("CxlStsRsnInf", "AddtlInf")).orElse(null));
    }

    @Override
    public String toString() {
        return "camt.029 case " + caseId + " " + status.code()
                + (rejectionReason == null ? "" : " (" + rejectionReason.code() + ")");
    }
}
